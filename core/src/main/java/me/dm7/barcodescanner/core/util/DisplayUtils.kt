package me.dm7.barcodescanner.core.util

import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.view.WindowManager

/**
 * Utility functions for obtaining display dimensions and orientation.
 */
object DisplayUtils {

    /**
     * Returns the available display size in pixels.
     *
     * The returned dimensions may differ from the physical screen resolution
     * depending on system decorations and windowing mode.
     *
     * @param context Context used to access the window service.
     *
     * @return A point containing the display width and height, or `(0, 0)` if the
     * window service is unavailable.
     */
    fun getScreenResolution(context: Context): Point {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val display = windowManager?.defaultDisplay
        val screenResolution = Point()
        display?.getSize(screenResolution)

        return screenResolution
    }

    /**
     * Determines the current screen orientation from the display dimensions.
     *
     * The orientation is determined by comparing the display width and height,
     * rather than using the application's configuration orientation.
     *
     * @param context Context used to access the window service.
     *
     * @return [Configuration.ORIENTATION_PORTRAIT],
     * [Configuration.ORIENTATION_LANDSCAPE], or
     * [Configuration.ORIENTATION_SQUARE], or
     * [Configuration.ORIENTATION_UNDEFINED] if the window service is unavailable.
     */
    fun getScreenOrientation(context: Context): Int {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return Configuration.ORIENTATION_UNDEFINED

        val display = windowManager.defaultDisplay

        return if (display.width == display.height) {
            Configuration.ORIENTATION_SQUARE
        } else if (display.width < display.height) {
            Configuration.ORIENTATION_PORTRAIT
        } else {
            Configuration.ORIENTATION_LANDSCAPE
        }
    }
}
