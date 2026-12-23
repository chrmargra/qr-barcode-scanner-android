package me.dm7.barcodescanner.core.camera

/**
 * Indicates that the requested camera is unavailable or cannot be identified.
 *
 * Used internally to distinguish camera availability failures from errors
 * that occur while opening an existing camera.
 *
 * @param message Description of the camera availability failure.
 * @param cause Optional underlying cause of the failure.
 */
internal class CameraUnavailableException(
    message: String,
    cause: Throwable? = null
) : RuntimeException(message, cause)
