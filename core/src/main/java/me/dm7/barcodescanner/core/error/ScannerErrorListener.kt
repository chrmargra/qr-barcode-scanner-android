package me.dm7.barcodescanner.core.error

/**
 * Listener for errors encountered while initializing or operating the scanner.
 *
 * Error callbacks dispatched by the scanner are delivered on the Android
 * main thread.
 */
fun interface ScannerErrorListener {

    /**
     * Called when the scanner encounters an error.
     *
     * @param error Information about the scanner error.
     */
    fun onError(error: ScannerError)
}
