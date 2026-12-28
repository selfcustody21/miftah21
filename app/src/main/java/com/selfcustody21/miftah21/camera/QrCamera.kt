// Copyright (C) 2026 SelfCustody21
// SPDX-License-Identifier: GPL-3.0-only

package com.selfcustody21.miftah21.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import android.view.TextureView
import com.selfcustody21.miftah21.bitcoin.AnimatedPsbt
import com.selfcustody21.miftah21.bitcoin.AnimatedVault

/**
 * Android's own camera, only to find one QR code. No picture is saved. After the first whole QR code, when the screen is
 * left and when the app goes to the background, the camera is closed and the last picture is wiped.
 */
class QrCamera(
    private val context: Context,
    /** On the main thread. The camera is already closed, except for [QrFound.Parts]. Whoever gets the words must wipe them. */
    private val onFound: (QrFound) -> Unit,
    /** On the main thread: for some seconds there is a QR code that cannot be read, or it can be read again. */
    private val onUnclear: (Boolean) -> Unit = {},
    /** On the main thread: the camera cannot be used now. */
    private val onProblem: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null

    val isAllowed: Boolean
        get() = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    val isMissing: Boolean
        get() = !context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    /** Shows the camera in [view], which must be ready, until it finds a QR code. Call it on the main thread. */
    fun start(view: TextureView, wanted: QrKind) {
        stop()
        session = try {
            Session(view, wanted).also { it.open() }
        } catch (_: CameraAccessException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (session == null) onProblem()
    }

    /** Closes the camera before it returns. A QR code that was found but not given yet is wiped. */
    fun stop() {
        session?.close(cancel = true)
        session = null
        onUnclear(false)
    }

    /** Again after each change of size, because the phone was turned. */
    fun fit(view: TextureView) {
        session?.fit(view)
    }

    private inner class Session(view: TextureView, private val wanted: QrKind) {
        private val manager = context.getSystemService(CameraManager::class.java)
        private val id: String
        private val turned: Boolean
        private val size: Size
        private val focuses: Boolean
        private val surface: Surface
        private val pictures: ImageReader
        private val thread = HandlerThread("Miftah21 camera")
        private val middle: Rect?

        /** Only the square in the middle is read, because the screen shows only that. */
        private val side: Int
        private val light: ByteArray
        private val clarity = Clarity()

        /** The parts of an animated code are forgotten with this session. Only used on [thread]. */
        private val vault = AnimatedVault()
        private val payment = AnimatedPsbt()
        private var parts: QrFound.Parts? = null

        /** Guards everything below. While it is held, no picture can be copied and the camera cannot open. */
        private val lock = Any()
        private var camera: CameraDevice? = null
        private var isClosed = false

        @Volatile
        private var isCancelled = false

        init {
            val all = manager.cameraIdList.associateWith(manager::getCameraCharacteristics)
            val back = all.entries.firstOrNull {
                it.value[CameraCharacteristics.LENS_FACING] == CameraCharacteristics.LENS_FACING_BACK
            }
            val (name, facts) = back ?: all.entries.firstOrNull() ?: throw IllegalArgumentException("No camera")
            id = name
            turned = (facts[CameraCharacteristics.SENSOR_ORIENTATION] ?: 90) % 180 != 0
            focuses = facts[CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES]
                ?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) == true
            val map = facts[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP] ?: throw IllegalArgumentException("No sizes")
            val shown = map.getOutputSizes(SurfaceTexture::class.java).orEmpty().toSet()
            // Large enough for one QR code with a whole payment, and small enough to read many pictures in a second.
            size = map.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
                .filter { it in shown && it.width * it.height <= MAX_POINTS }
                .maxByOrNull { it.width * it.height } ?: throw IllegalArgumentException("No size")
            val texture = view.surfaceTexture ?: throw IllegalArgumentException("Not ready")
            texture.setDefaultBufferSize(size.width, size.height)
            surface = Surface(texture)
            side = minOf(size.width, size.height)
            light = ByteArray(side * side)
            val mayPoint = focuses && (facts[CameraCharacteristics.CONTROL_MAX_REGIONS_AF] ?: 0) > 0
            middle = facts[CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE]?.takeIf { mayPoint }?.let {
                val half = minOf(it.width(), it.height()) / 4
                Rect(it.width() / 2 - half, it.height() / 2 - half, it.width() / 2 + half, it.height() / 2 + half)
            }
            pictures = ImageReader.newInstance(size.width, size.height, ImageFormat.YUV_420_888, 2)
            fit(view)
        }

        fun open() {
            thread.start()
            val handler = Handler(thread.looper)
            pictures.setOnImageAvailableListener({ read() }, handler)
            try {
                manager.openCamera(id, Opened(handler), handler)
            } catch (_: CameraAccessException) {
                fail()
            } catch (_: SecurityException) {
                fail()
            } catch (_: IllegalArgumentException) {
                fail()
            }
        }

        private inner class Opened(private val handler: Handler) : CameraDevice.StateCallback() {
            override fun onOpened(device: CameraDevice) = synchronized(lock) {
                if (isClosed) {
                    device.close()
                } else {
                    camera = device
                    try {
                        // Its replacement needs Android 9, and Miftah21 works from Android 8.
                        @Suppress("DEPRECATION")
                        device.createCaptureSession(listOf(surface, pictures.surface), Ready(device, handler), handler)
                    } catch (_: CameraAccessException) {
                        fail()
                    } catch (_: IllegalStateException) {
                        fail()
                    }
                }
            }

            override fun onDisconnected(device: CameraDevice) = fail()

            override fun onError(device: CameraDevice, error: Int) = fail()
        }

        private inner class Ready(private val device: CameraDevice, private val handler: Handler) :
            CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession): Unit = synchronized(lock) {
                if (isClosed) return
                try {
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(surface)
                        addTarget(pictures.surface)
                        if (focuses) set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                        // The code is in the middle, and not what is behind the screen that shows it.
                        middle?.let {
                            val area = MeteringRectangle(it, MeteringRectangle.METERING_WEIGHT_MAX)
                            set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(area))
                        }
                    }
                    session.setRepeatingRequest(request.build(), null, handler)
                } catch (_: CameraAccessException) {
                    fail()
                } catch (_: IllegalStateException) {
                    fail()
                }
            }

            override fun onConfigureFailed(session: CameraCaptureSession) = fail()
        }

        private fun read() {
            synchronized(lock) {
                if (isClosed) return
                val picture = pictures.acquireLatestImage() ?: return
                try {
                    copyLight(picture)
                } finally {
                    picture.close()
                }
            }
            // Not under the lock: this can be slow, and closing the camera must never wait for it.
            val found = QrFrame.read(light, side, side, wanted, vault, payment)
            clarity.after(found, SystemClock.elapsedRealtime())?.let { isUnclear ->
                main.post { if (!isCancelled) onUnclear(isUnclear) }
            }
            if (found == null || found == QrFound.Unclear) return
            if (found is QrFound.Parts) {
                // The camera sees the same part many times.
                if (found != parts) main.post { if (!isCancelled) onFound(found) }
                parts = found
                return
            }
            val isLate = synchronized(lock) { isClosed.also { close(cancel = false) } }
            if (isLate) {
                found.wipe()
            } else {
                main.post { if (isCancelled) found.wipe() else onFound(found) }
            }
        }

        private fun QrFound.wipe() {
            (this as? QrFound.Seed)?.words?.fill(0)
        }

        /** Only the brightness. The colors are never read. */
        private fun copyLight(picture: Image) {
            val plane = picture.planes[0]
            val from = plane.buffer
            val left = (size.width - side) / 2 * plane.pixelStride
            val top = (size.height - side) / 2
            for (row in 0 until side) {
                val start = (top + row) * plane.rowStride + left
                if (plane.pixelStride == 1) {
                    from.position(start)
                    from.get(light, row * side, side)
                } else {
                    for (x in 0 until side) light[row * side + x] = from.get(start + x * plane.pixelStride)
                }
            }
        }

        private fun fail() {
            close(cancel = false)
            main.post { if (!isCancelled) onProblem() }
        }

        /**
         * Closes the camera at once and wipes the picture. If a picture is being read at this moment, [QrFrame]
         * wipes its black and white copy when it ends, and what it found is wiped too.
         */
        fun close(cancel: Boolean) {
            if (cancel) isCancelled = true
            synchronized(lock) {
                if (isClosed) return
                isClosed = true
                camera?.close()
                camera = null
                pictures.close()
                surface.release()
                light.fill(0)
                thread.quitSafely()
            }
        }

        /**
         * Android fills the view with the whole picture and turns it only for a phone held upright.
         * This gives the picture its real shape back, turns it, and fills the view.
         */
        fun fit(view: TextureView) {
            if (view.width == 0 || view.height == 0) return
            val rotation = when (view.display?.rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
            val width = (if (turned) size.height else size.width).toFloat()
            val height = (if (turned) size.width else size.height).toFloat()
            val centerX = view.width / 2f
            val centerY = view.height / 2f
            val sideways = rotation % 180 != 0
            val fill = maxOf(
                view.width / (if (sideways) height else width),
                view.height / (if (sideways) width else height),
            )
            view.setTransform(
                Matrix().apply {
                    setScale(width / view.width, height / view.height, centerX, centerY)
                    postRotate(-rotation.toFloat(), centerX, centerY)
                    postScale(fill, fill, centerX, centerY)
                },
            )
        }
    }

    private companion object {
        const val MAX_POINTS = 1920 * 1440
    }
}
