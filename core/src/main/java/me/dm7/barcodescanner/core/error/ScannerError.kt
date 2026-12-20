package me.dm7.barcodescanner.core.error

/**
 * Represents an error encountered while initializing or operating the scanner.
 *
 * @property type Category identifying the scanner error.
 * @property cause Underlying exception that caused the error, or `null` if
 * no exception is available.
 */
data class ScannerError(
    val type: ScannerErrorType,
    val cause: Throwable? = null
)
