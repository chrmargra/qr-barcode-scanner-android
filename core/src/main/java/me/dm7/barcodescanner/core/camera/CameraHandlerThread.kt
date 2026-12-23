package me.dm7.barcodescanner.core.camera

import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import me.dm7.barcodescanner.core.BarcodeScannerView
import me.dm7.barcodescanner.core.error.ScannerError
import me.dm7.barcodescanner.core.error.ScannerErrorType
import me.dm7.barcodescanner.core.logger.QRBarcodeLogger

// This code is mostly based on the top answer here: http://stackoverflow.com/questions/18149964/best-use-of-handlerthread-over-other-similar-classes
private const val HANDLER_THREAD_NAME = "CameraHandlerThread"

/**
 * Background thread used to open a camera without blocking the Android main
 * thread.
 *
 * The thread starts during construction. Camera-open results are delivered
 * to the associated [BarcodeScannerView] on the main thread.
 *
 * If this thread is no longer the active camera handler for the scanner
 * when a result is delivered, the result is discarded and any opened camera
 * is released.
 *
 * @param scannerView Scanner view that receives camera-open results.
 */
open class CameraHandlerThread(
    private val scannerView: BarcodeScannerView
) : HandlerThread(HANDLER_THREAD_NAME) {

    init {
        start()
    }

    /**
     * Attempts to open the camera identified by [cameraId] asynchronously.
     *
     * If the camera is opened successfully, it is delivered to the scanner
     * to initialize the preview.
     *
     * If the requested camera is unavailable, a CAMERA_UNAVAILABLE error is
     * dispatched. Other camera-opening failures are reported as CAMERA_OPEN_FAILED.
     *
     * Camera cleanup is attempted before reporting an opening failure.
     *
     * If this thread is no longer the active camera handler for the scanner
     * when the result is delivered, the result is discarded and any opened
     * camera is released.
     *
     * If camera wrapper creation fails, the opened camera is released,
     * scanner cleanup is attempted and a SCANNER_SETUP_FAILED error is dispatched.
     *
     * The scanner is notified when the opening result has been processed,
     * allowing deferred camera-start requests to proceed.
     *
     * @param cameraId Identifier of the camera to open, or `-1` to use the
     * default back-facing camera selected by Android.
     */
    open fun startCamera(cameraId: Int) {
        val localHandler = Handler(looper)

        localHandler.post {
            val result = CameraUtils.getCameraInstanceResult(cameraId = cameraId)
            val mainHandler = Handler(Looper.getMainLooper())

            mainHandler.post main@{
                try {
                    if (!scannerView.isCameraHandlerThreadActive(thread = this@CameraHandlerThread)) {
                        result.getOrNull()?.let { camera ->
                            try {
                                camera.release()
                            } catch (exception: RuntimeException) {
                                QRBarcodeLogger.error(
                                    tag = HANDLER_THREAD_NAME,
                                    message = "Failed to release a camera from a cancelled session.",
                                    throwable = exception
                                )
                            }
                        }

                        return@main
                    }

                    result.fold(
                        onSuccess = { camera ->
                            val cameraWrapper = try {
                                CameraWrapper.getWrapper(
                                    camera = camera,
                                    cameraId = cameraId
                                )
                            } catch (exception: RuntimeException) {
                                try {
                                    camera.release()
                                } catch (cleanupException: RuntimeException) {
                                    exception.addSuppressed(cleanupException)
                                }

                                try {
                                    scannerView.stopCamera()
                                } catch (cleanupException: RuntimeException) {
                                    exception.addSuppressed(cleanupException)
                                }

                                scannerView.dispatchScannerError(
                                    error = ScannerError(
                                        type = ScannerErrorType.SCANNER_SETUP_FAILED,
                                        cause = exception
                                    )
                                )

                                return@fold
                            }

                            scannerView.setupCameraPreview(cameraWrapper = cameraWrapper)
                        },
                        onFailure = { exception ->
                            val errorType = if (exception is CameraUnavailableException) {
                                ScannerErrorType.CAMERA_UNAVAILABLE
                            } else {
                                ScannerErrorType.CAMERA_OPEN_FAILED
                            }

                            try {
                                scannerView.stopCamera()
                            } catch (cleanupException: RuntimeException) {
                                exception.addSuppressed(exception = cleanupException)
                            }

                            scannerView.dispatchScannerError(
                                error = ScannerError(
                                    type = errorType,
                                    cause = exception
                                )
                            )
                        }
                    )
                } finally {
                    scannerView.onCameraOpenFinished(thread = this@CameraHandlerThread)
                }
            }
        }
    }
}
