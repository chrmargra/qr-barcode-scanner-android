package me.dm7.barcodescanner.core.logger

import android.util.Log
import me.dm7.barcodescanner.core.BuildConfig

private const val DEFAULT_TAG = "QRBarcodeScanner"

/**
 * Logging utility used internally by the barcode scanner modules.
 *
 * Logging is enabled only when the core library module is built in debug mode.
 * The consuming application's build type does not affect this behavior.
 *
 * All logging methods are no-ops when using a release build of the core library.
 */
object QRBarcodeLogger {

    /**
     * Writes a verbose message in debug builds.
     *
     * @param tag Android log tag. Defaults to the library logger name.
     * @param message Message to write.
     */
    fun verbose(
        tag: String = DEFAULT_TAG,
        message: String
    ) {
        if (BuildConfig.DEBUG) Log.v(tag, message)
    }

    /**
     * Writes an error and its associated throwable in debug builds.
     *
     * @param tag Android log tag. Defaults to the library logger name.
     * @param message Error message.
     * @param throwable Error associated with the message.
     */
    fun error(
        tag: String = DEFAULT_TAG,
        message: String,
        throwable: Throwable
    ) {
        if (BuildConfig.DEBUG) Log.e(tag, message, throwable)
    }
}
