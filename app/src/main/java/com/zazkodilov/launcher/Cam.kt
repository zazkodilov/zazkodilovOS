package com.zazkodilov.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/**
 * Мгновенная съёмка без системного меню камеры (Camera2, без превью на экране).
 * Камера открывается заранее (когда ты заходишь на экран ИИ) и «прогревается»,
 * поэтому снимок делается сразу после нажатия.
 */
class InstantCamera(private val ctx: Context, private val main: Handler) {
    private var thread: HandlerThread? = null
    private var bg: Handler? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var previewReader: ImageReader? = null
    private var jpegReader: ImageReader? = null
    private var sensorOrientation = 90
    private var opening = false
    private var ready = false
    private var readyAt = 0L
    private var busy = false
    private var waiting: Pair<File, (File?) -> Unit>? = null

    private val stateCb = object : CameraDevice.StateCallback() {
        override fun onOpened(d: CameraDevice) {
            if (bg == null) { d.close(); return }   // уже закрыли, пока камера открывалась
            device = d; startSession(d)
        }
        override fun onDisconnected(d: CameraDevice) { d.close(); fail() }
        override fun onError(d: CameraDevice, error: Int) { d.close(); fail() }
    }

    @SuppressLint("MissingPermission")
    fun open() {
        if (device != null || opening) return
        opening = true
        try {
            val mgr = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val ids = mgr.cameraIdList
            val id = ids.firstOrNull { mgr.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
                ?: ids.firstOrNull()
            if (id == null) { fail(); return }
            val ch = mgr.getCameraCharacteristics(id)
            sensorOrientation = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (map == null) { fail(); return }
            val jSizes = map.getOutputSizes(ImageFormat.JPEG)
            val pSizes = map.getOutputSizes(ImageFormat.YUV_420_888)
            if (jSizes == null || jSizes.isEmpty() || pSizes == null || pSizes.isEmpty()) { fail(); return }
            val jpeg = jSizes.filter { max(it.width, it.height) <= 2048 }.maxByOrNull { it.width * it.height }
                ?: jSizes.minByOrNull { it.width * it.height }!!
            val prev = pSizes.filter { it.width <= 1280 && it.height <= 960 }.minByOrNull { abs(it.width * it.height - 640 * 480) }
                ?: pSizes.minByOrNull { it.width * it.height }!!

            val t = HandlerThread("instant-cam"); t.start()
            thread = t
            val h = Handler(t.looper)
            bg = h

            previewReader = ImageReader.newInstance(prev.width, prev.height, ImageFormat.YUV_420_888, 2).also { r ->
                r.setOnImageAvailableListener({ rd ->
                    try { rd.acquireLatestImage()?.close() } catch (e: Exception) { }
                }, h)
            }
            jpegReader = ImageReader.newInstance(jpeg.width, jpeg.height, ImageFormat.JPEG, 2)
            mgr.openCamera(id, stateCb, h)
        } catch (e: Exception) {
            fail()
        }
    }

    @Suppress("DEPRECATION")
    private fun startSession(d: CameraDevice) {
        try {
            val pr = previewReader ?: run { fail(); return }
            val jr = jpegReader ?: run { fail(); return }
            d.createCaptureSession(listOf(pr.surface, jr.surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    session = s
                    try {
                        val rb = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                        rb.addTarget(pr.surface)
                        rb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                        s.setRepeatingRequest(rb.build(), null, bg)
                        ready = true; opening = false; readyAt = SystemClock.uptimeMillis()
                        val w = waiting
                        if (w != null) { waiting = null; shoot(w.first, w.second) }
                    } catch (e: Exception) { fail() }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) { fail() }
            }, bg)
        } catch (e: Exception) {
            fail()
        }
    }

    /** Сделать снимок. Если камера ещё прогревается — снимет сразу, как будет готова. */
    fun capture(file: File, cb: (File?) -> Unit) {
        if (busy) return
        busy = true
        if (!ready) { waiting = file to cb; open(); return }
        shoot(file, cb)
    }

    private fun shoot(file: File, cb: (File?) -> Unit) {
        val h = bg
        if (h == null) { done(cb, null); return }
        // даём автоэкспозиции хотя бы ~0,4 с после старта потока кадров
        val delay = max(0L, 400L - (SystemClock.uptimeMillis() - readyAt))
        h.postDelayed({ doShoot(file, cb) }, delay)
    }

    private fun doShoot(file: File, cb: (File?) -> Unit) {
        val d = device; val s = session; val jr = jpegReader
        if (d == null || s == null || jr == null) { done(cb, null); return }
        try {
            jr.setOnImageAvailableListener({ r ->
                var ok = false
                try {
                    val img = r.acquireLatestImage()
                    if (img != null) {
                        val buf = img.planes[0].buffer
                        val bytes = ByteArray(buf.remaining())
                        buf.get(bytes)
                        img.close()
                        file.outputStream().use { it.write(bytes) }
                        ok = true
                    }
                } catch (e: Exception) { }
                done(cb, if (ok) file else null)
            }, bg)
            val rb = d.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            rb.addTarget(jr.surface)
            rb.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            rb.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            rb.set(CaptureRequest.JPEG_ORIENTATION, sensorOrientation)
            rb.set(CaptureRequest.JPEG_QUALITY, 90.toByte())
            s.capture(rb.build(), null, bg)
        } catch (e: Exception) {
            done(cb, null)
        }
    }

    private fun done(cb: (File?) -> Unit, f: File?) {
        busy = false
        main.post { cb(f) }
    }

    private fun fail() {
        val w = waiting
        waiting = null
        close()
        if (w != null) done(w.second, null) else busy = false
    }

    fun close() {
        ready = false; opening = false
        try { session?.stopRepeating() } catch (e: Exception) { }
        try { session?.close() } catch (e: Exception) { }
        try { device?.close() } catch (e: Exception) { }
        try { previewReader?.close() } catch (e: Exception) { }
        try { jpegReader?.close() } catch (e: Exception) { }
        session = null; device = null; previewReader = null; jpegReader = null
        try { thread?.quitSafely() } catch (e: Exception) { }
        thread = null; bg = null
    }
}
