package me.dm7.barcodescanner.zxing

import com.google.zxing.Result

/**
 * Receives barcode scan results produced by [ZXingScannerView].
 *
 * Results are delivered on the Android main thread. After a successful decode,
 * the camera preview is stopped and the registered handler is cleared.
 * Call [ZXingScannerView.resumeCameraPreview] to continue scanning.
 */
interface ResultHandler {

    /**
     * Handles a successfully decoded barcode result.
     *
     * Called on the Android main thread after the camera preview has stopped.
     *
     * @param rawResult The decoded ZXing result.
     */
    fun handleResult(rawResult: Result)
}
