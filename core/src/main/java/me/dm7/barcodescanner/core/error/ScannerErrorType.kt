package me.dm7.barcodescanner.core.error

/**
 * Categories of errors that can occur during scanner initialization and operation.
 */
enum class ScannerErrorType {

    /** No camera is available, or the requested camera identifier is invalid. */
    CAMERA_UNAVAILABLE,

    /** The requested camera could not be opened. */
    CAMERA_OPEN_FAILED,

    /** The camera preview could not be initialized or started. */
    CAMERA_PREVIEW_FAILED,

    /** An error occurred while starting or cancelling autofocus. */
    CAMERA_AUTOFOCUS_FAILED,

    /** An error occurred while initializing the scanner infrastructure. */
    SCANNER_SETUP_FAILED,

    /** The camera reported an error while it was operating. */
    CAMERA_RUNTIME_FAILED
}
