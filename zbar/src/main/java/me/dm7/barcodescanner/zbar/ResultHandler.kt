package me.dm7.barcodescanner.zbar

/**
 * Receives barcode scan results produced by [ZBarScannerView].
 *
 * Results are delivered on the Android main thread. After a result is delivered,
 * the camera preview is stopped and the registered handler is cleared. Call
 * [ZBarScannerView.resumeCameraPreview] to continue scanning.
 */
interface ResultHandler {

    /**
     * Handles a barcode scan result produced by ZBar.
     *
     * Called on the Android main thread after the camera preview has stopped.
     * The result may contain nullable barcode data.
     *
     * @param rawResult The result returned by the ZBar scanner.
     */
    fun handleResult(rawResult: Result)
}
