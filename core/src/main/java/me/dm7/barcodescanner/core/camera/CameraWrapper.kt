package me.dm7.barcodescanner.core.camera

import android.hardware.Camera

/**
 * Associates an opened legacy [Camera] instance with the identifier requested
 * when opening it.
 *
 * The camera identifier may be `-1` when the default camera is selected.
 *
 * @property camera Opened camera instance.
 * @property cameraId Requested camera identifier, or `-1` for the default camera.
 */
class CameraWrapper private constructor(
    val camera: Camera,
    val cameraId: Int
) {

    companion object {

        /**
         * Creates a camera wrapper when [camera] is available.
         *
         * @param camera Camera instance to wrap, or `null`.
         * @param cameraId Identifier associated with the camera.
         * @return A new wrapper, or `null` when [camera] is `null`.
         */
        fun getWrapper(
            camera: Camera?,
            cameraId: Int
        ): CameraWrapper? = if (camera == null) {
            null
        } else {
            CameraWrapper(
                camera = camera,
                cameraId = cameraId
            )
        }
    }
}
