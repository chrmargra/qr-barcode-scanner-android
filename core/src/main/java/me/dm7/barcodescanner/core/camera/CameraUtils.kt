package me.dm7.barcodescanner.core.camera

import android.hardware.Camera

private const val DEFAULT_CAMERA_ID = -1
private const val NO_CAMERAS = 0

/**
 * Utility functions for selecting, opening, and inspecting legacy Android cameras.
 */
object CameraUtils {

    /**
     * Attempts to open the preferred camera.
     *
     * A back-facing camera is preferred. If none exists, another available
     * camera is selected.
     *
     * @return The opened camera, or `null` if no camera is available or the
     * selected camera cannot be opened.
     */
    fun getCameraInstance(): Camera? =
        try {
            getCameraInstance(cameraId = getDefaultCameraId())
        } catch (_: RuntimeException) {
            null
        }

    /**
     * Attempts to open the camera identified by [cameraId].
     *
     * Passing `-1` uses the system default camera. Camera opening is delegated
     * to [getCameraInstanceResult].
     *
     * @param cameraId Identifier of the camera to open, or `-1` for the system default.
     *
     * @return The opened camera, or `null` if no camera is available, the identifier
     * is invalid, or the camera cannot be opened.
     */
    fun getCameraInstance(cameraId: Int): Camera? =
        getCameraInstanceResult(cameraId = cameraId).getOrNull()

    /**
     * Returns the preferred camera identifier.
     *
     * A back-facing camera is preferred. If none exists, the last enumerated
     * camera is returned.
     *
     * @return The selected camera identifier, or `-1` when no camera is available.
     */
    fun getDefaultCameraId(): Int {
        val numberOfCameras = Camera.getNumberOfCameras()
        val cameraInfo = Camera.CameraInfo()
        var defaultCameraId = DEFAULT_CAMERA_ID

        for (cameraId in 0 until numberOfCameras) {
            defaultCameraId = cameraId
            Camera.getCameraInfo(cameraId, cameraInfo)
            if (cameraInfo.facing == Camera.CameraInfo.CAMERA_FACING_BACK) return cameraId
        }

        return defaultCameraId
    }

    /**
     * Checks whether [camera] supports torch mode.
     *
     * The camera must have a non-null current flash mode and explicitly
     * support [Camera.Parameters.FLASH_MODE_TORCH].
     *
     * @param camera Camera instance to inspect, or `null`.
     *
     * @return `true` if torch mode is supported, or `false` otherwise.
     */
    fun isFlashSupported(camera: Camera?): Boolean {
        // Credits: Top answer at http://stackoverflow.com/a/19599365/868173
        if (camera == null) return false

        val parameters = camera.parameters
        if (parameters.flashMode == null) return false

        val supportedFlashModes = parameters.supportedFlashModes ?: return false

        return Camera.Parameters.FLASH_MODE_TORCH in supportedFlashModes
    }

    /**
     * Attempts to open the camera identified by [cameraId].
     *
     * Camera enumeration and identifier validity are checked before attempting
     * to open the camera.
     *
     * Returns a failed result containing [CameraUnavailableException] if camera
     * enumeration fails, no cameras are available, the requested identifier is
     * invalid, or the camera opening operation returns `null`.
     *
     * Other runtime exceptions encountered while opening the camera are preserved
     * as the failure cause.
     *
     * @param cameraId Identifier of the camera to open, or `-1` for the system default.
     *
     * @return A [Result] containing the opened camera or the failure cause.
     */
    internal fun getCameraInstanceResult(cameraId: Int): Result<Camera> {
        val numberOfCameras = try {
            Camera.getNumberOfCameras()
        } catch (exception: RuntimeException) {
            return Result.failure(
                exception = CameraUnavailableException(
                    message = "Unable to enumerate available cameras.",
                    cause = exception
                )
            )
        }

        if (numberOfCameras == NO_CAMERAS) {
            return Result.failure(
                exception = CameraUnavailableException(
                    message = "No cameras are available."
                )
            )
        }

        if (cameraId != DEFAULT_CAMERA_ID && cameraId !in 0 until numberOfCameras) {
            return Result.failure(
                exception = CameraUnavailableException(
                    message = "Camera with ID $cameraId is unavailable."
                )
            )
        }

        return try {
            val camera = if (cameraId == DEFAULT_CAMERA_ID) {
                Camera.open()
            } else {
                Camera.open(cameraId)
            }

            if (camera == null) {
                Result.failure(
                    exception = CameraUnavailableException(
                        message = "The default camera is unavailable."
                    )
                )
            } else {
                Result.success(value = camera)
            }
        } catch (exception: RuntimeException) {
            Result.failure(exception = exception)
        }
    }
}
