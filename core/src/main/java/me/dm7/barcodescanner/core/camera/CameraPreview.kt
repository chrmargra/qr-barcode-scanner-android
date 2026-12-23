package me.dm7.barcodescanner.core.camera

import android.content.Context
import android.content.res.Configuration
import android.graphics.Point
import android.hardware.Camera
import android.os.Handler
import android.util.AttributeSet
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import me.dm7.barcodescanner.core.logger.QRBarcodeLogger
import me.dm7.barcodescanner.core.util.DisplayUtils
import kotlin.math.abs
import kotlin.math.max

private const val TAG = "CameraPreview"
private const val ROTATION_DEGREES_0 = 0
private const val ROTATION_DEGREES_90 = 90
private const val ROTATION_DEGREES_180 = 180
private const val ROTATION_DEGREES_270 = 270
private const val FULL_ROTATION_DEGREES = 360
private const val HALF_ROTATION_DEGREES = 180
private const val NO_ROTATION_DEGREES = 0
private const val DELAY = 1000L
private const val DEFAULT_CAMERA_ID = -1

/**
 * Surface responsible for displaying and configuring the legacy camera preview.
 *
 * It calculates display orientation, selects an appropriate preview size,
 * controls preview scaling and provides periodic autofocus. Instances are
 * normally created and managed by [me.dm7.barcodescanner.core.BarcodeScannerView].
 */
open class CameraPreview : SurfaceView, SurfaceHolder.Callback {

    private var cameraWrapper: CameraWrapper? = null
    private var autoFocusHandler: Handler? = null
    private var previewing = true
    private var autoFocusState = true
    private var surfaceCreatedState = false
    private var scaleToFillState = true
    private var previewCallback: Camera.PreviewCallback? = null
    private var storedAspectTolerance = 0.1f

    internal var onPreviewError: ((Throwable) -> Unit)? = null

    private var autoFocusErrorReported = false
    internal var onAutoFocusError: ((Throwable) -> Unit)? = null

    private val activeCameraWrapper: CameraWrapper
        get() = cameraWrapper ?: throw NullPointerException()

    private val doAutoFocus = Runnable {
        if (
            cameraWrapper != null &&
            previewing &&
            autoFocusState &&
            surfaceCreatedState
        ) {
            safeAutoFocus()
        }
    }

    // Mimic continuous auto-focusing
    private var autoFocusCB = Camera.AutoFocusCallback { _, _ ->
        if (cameraWrapper != null && previewing && autoFocusState) {
            scheduleAutoFocus()
        }
    }

    /**
     * Camera preview orientation in degrees for the current display rotation.
     *
     * The value is one of `0`, `90`, `180` or `270`, or `0` when no camera is attached.
     */
    open val displayOrientation: Int
        get() {
            val currentCameraWrapper = cameraWrapper
                ?: return NO_ROTATION_DEGREES // If we don't have a camera set there is no orientation so return dummy value


            val info = Camera.CameraInfo()

            val cameraId = if (currentCameraWrapper.cameraId == DEFAULT_CAMERA_ID) {
                CameraUtils.getDefaultCameraId()
            } else {
                currentCameraWrapper.cameraId
            }

            if (cameraId == DEFAULT_CAMERA_ID) return NO_ROTATION_DEGREES

            Camera.getCameraInfo(cameraId, info)

            val service =
                context.getSystemService(Context.WINDOW_SERVICE) ?: throw NullPointerException()
            val windowManager = service as WindowManager

            return getDisplayOrientation(
                windowManager = windowManager,
                info = info
            )
        }

    constructor(
        context: Context,
        cameraWrapper: CameraWrapper?,
        previewCallback: Camera.PreviewCallback?
    ) : super(context) {
        init(cameraWrapper, previewCallback)
    }

    constructor(
        context: Context,
        attrs: AttributeSet?,
        cameraWrapper: CameraWrapper?,
        previewCallback: Camera.PreviewCallback?
    ) : super(context, attrs) {
        init(cameraWrapper, previewCallback)
    }

    /**
     * Configures the surface holder and attaches the supplied camera and preview callback.
     *
     * This method is called during construction. Overrides must not depend on
     * subclass properties having already been initialized.
     *
     * @param cameraWrapper Camera wrapper to attach, or `null` if unavailable.
     * @param previewCallback Callback for camera preview frames, or `null`.
     */
    open fun init(
        cameraWrapper: CameraWrapper?,
        previewCallback: Camera.PreviewCallback?
    ) {
        setCamera(
            cameraWrapper = cameraWrapper,
            previewCallback = previewCallback
        )
        autoFocusHandler = Handler()
        holder.addCallback(this)
        holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS)
    }

    /**
     * Replaces the camera and preview callback used by this surface.
     *
     * Passing a null camera wrapper detaches the camera, cancels pending
     * autofocus attempts and unregisters the surface callback.
     *
     * This method does not automatically stop the camera preview or release
     * the camera resources.
     *
     * @param cameraWrapper Camera wrapper to attach, or `null` to detach it.
     * @param previewCallback Callback for camera preview frames, or `null`.
     */
    open fun setCamera(
        cameraWrapper: CameraWrapper?,
        previewCallback: Camera.PreviewCallback?
    ) {
        this.cameraWrapper = cameraWrapper
        this.previewCallback = previewCallback

        if (cameraWrapper == null) {
            autoFocusHandler?.removeCallbacks(doAutoFocus)
            holder.removeCallback(this)
        }
    }

    /**
     * Controls whether the preview is scaled to fill its parent while preserving
     * its aspect ratio.
     *
     * Filling the parent may crop part of the preview. The change takes effect
     * the next time the preview layout is configured.
     *
     * @param scaleToFill Whether the preview should fill its parent.
     */
    open fun setShouldScaleToFill(scaleToFill: Boolean) {
        scaleToFillState = scaleToFill
    }

    /**
     * Sets the maximum absolute aspect-ratio difference accepted when selecting
     * a supported camera preview size.
     *
     * If no size matches, the size with the closest height is selected.
     * The default tolerance is 0.1.
     *
     * The new tolerance is used the next time preview parameters are configured.
     *
     * @param aspectTolerance Maximum allowed absolute aspect-ratio difference.
     */
    open fun setAspectTolerance(aspectTolerance: Float) {
        storedAspectTolerance = aspectTolerance
    }

    override fun surfaceCreated(surfaceHolder: SurfaceHolder) {
        surfaceCreatedState = true
    }

    override fun surfaceChanged(
        surfaceHolder: SurfaceHolder,
        i: Int,
        i2: Int,
        i3: Int
    ) {
        if (surfaceHolder.surface == null) return

        stopCameraPreview()
        showCameraPreview()
    }

    override fun surfaceDestroyed(surfaceHolder: SurfaceHolder) {
        surfaceCreatedState = false
        stopCameraPreview()
    }

    /**
     * Configures and starts the camera preview.
     *
     * Display orientation, preview size, one-shot frame callback and autofocus
     * are configured automatically.
     *
     * Exceptions encountered during preview initialization are logged and
     * forwarded to the registered preview error callback.
     */
    open fun showCameraPreview() {
        if (cameraWrapper != null) {
            try {
                holder.addCallback(this)
                previewing = true
                setupCameraParameters()

                activeCameraWrapper.camera.setPreviewDisplay(holder)
                activeCameraWrapper.camera.setDisplayOrientation(displayOrientation)
                activeCameraWrapper.camera.setOneShotPreviewCallback(previewCallback)
                activeCameraWrapper.camera.startPreview()

                if (autoFocusState) {
                    if (surfaceCreatedState) {
                        // check if surface created before using autofocus
                        safeAutoFocus()
                    } else {
                        // wait 1 sec and then do check again
                        scheduleAutoFocus()
                    }
                }
            } catch (exception: Exception) {
                previewing = false
                autoFocusHandler?.removeCallbacks(doAutoFocus)

                QRBarcodeLogger.error(
                    tag = TAG,
                    message = exception.toString(),
                    throwable = exception
                )

                onPreviewError?.invoke(exception)
            }
        }
    }

    /**
     * Attempts to autofocus the active camera.
     *
     * If autofocus throws a runtime exception, another attempt is scheduled
     * and the error is reported once per consecutive failure sequence.
     *
     * A successful autofocus request resets the error notification state.
     */
    open fun safeAutoFocus() {
        try {
            activeCameraWrapper.camera.autoFocus(autoFocusCB)
            autoFocusErrorReported = false
        } catch (exception: RuntimeException) {
            // Workaround for autofocus errors on certain Sony devices.
            // See https://github.com/dm77/barcodescanner/issues/7
            scheduleAutoFocus()

            if (!autoFocusErrorReported) {
                autoFocusErrorReported = true
                onAutoFocusError?.invoke(exception)
            }
        }
    }

    /**
     * Cancels autofocus and stops the camera preview.
     *
     * Each camera operation is attempted independently so that a failure
     * does not prevent subsequent cleanup operations.
     *
     * The camera itself remains attached and can be restarted with
     * [showCameraPreview].
     */
    open fun stopCameraPreview() {
        previewing = false
        autoFocusHandler?.removeCallbacks(doAutoFocus)

        val camera = cameraWrapper?.camera ?: return

        safelyStopCameraAction {
            camera.cancelAutoFocus()
        }

        safelyStopCameraAction {
            camera.setOneShotPreviewCallback(null)
        }

        safelyStopCameraAction {
            camera.stopPreview()
        }
    }

    /**
     * Selects the most appropriate supported preview size and adjusts this view to
     * preserve the camera aspect ratio.
     */
    open fun setupCameraParameters() {
        val optimalSize = getOptimalPreviewSize()
        val parameters = activeCameraWrapper.camera.parameters
        val activeOptimalSize = optimalSize ?: throw NullPointerException()

        parameters.setPreviewSize(
            activeOptimalSize.width,
            activeOptimalSize.height
        )

        activeCameraWrapper.camera.parameters = parameters
        adjustViewSize(cameraSize = activeOptimalSize)
    }

    private fun adjustViewSize(cameraSize: Camera.Size) {
        val previewSize = convertSizeToLandscapeOrientation(
            size = Point(width, height)
        )

        val cameraRatio = cameraSize.width.toFloat() / cameraSize.height.toFloat()
        val screenRatio = previewSize.x.toFloat() / previewSize.y.toFloat()

        if (screenRatio > cameraRatio) {
            setViewSize(
                width = (previewSize.y * cameraRatio).toInt(),
                height = previewSize.y
            )
        } else {
            setViewSize(
                width = previewSize.x,
                height = (previewSize.x / cameraRatio).toInt()
            )
        }
    }

    private fun convertSizeToLandscapeOrientation(size: Point): Point =
        if (displayOrientation % HALF_ROTATION_DEGREES == NO_ROTATION_DEGREES) {
            size
        } else {
            Point(size.y, size.x)
        }

    private fun setViewSize(width: Int, height: Int) {
        val currentLayoutParams = layoutParams
        var tmpWidth: Int
        var tmpHeight: Int

        if (displayOrientation % HALF_ROTATION_DEGREES == NO_ROTATION_DEGREES) {
            tmpWidth = width
            tmpHeight = height
        } else {
            tmpWidth = height
            tmpHeight = width
        }

        if (scaleToFillState) {
            val currentParent = parent ?: throw NullPointerException()
            val parentView = currentParent as View
            val parentWidth = parentView.width
            val parentHeight = parentView.height
            val ratioWidth = parentWidth.toFloat() / tmpWidth.toFloat()
            val ratioHeight = parentHeight.toFloat() / tmpHeight.toFloat()

            val compensation = max(a = ratioWidth, b = ratioHeight)

            tmpWidth = Math.round(tmpWidth * compensation)
            tmpHeight = Math.round(tmpHeight * compensation)
        }

        val activeLayoutParams = currentLayoutParams ?: throw NullPointerException()

        activeLayoutParams.width = tmpWidth
        activeLayoutParams.height = tmpHeight
        layoutParams = activeLayoutParams
    }

    private fun getDisplayOrientation(
        windowManager: WindowManager,
        info: Camera.CameraInfo
    ): Int {
        val display = windowManager.defaultDisplay

        val degrees = when (display.rotation) {
            Surface.ROTATION_0 -> ROTATION_DEGREES_0
            Surface.ROTATION_90 -> ROTATION_DEGREES_90
            Surface.ROTATION_180 -> ROTATION_DEGREES_180
            Surface.ROTATION_270 -> ROTATION_DEGREES_270
            else -> ROTATION_DEGREES_0
        }

        val result: Int

        if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            val cameraRotation = (info.orientation + degrees) % FULL_ROTATION_DEGREES

            result =
                (FULL_ROTATION_DEGREES - cameraRotation) % FULL_ROTATION_DEGREES // Compensate the mirror
        } else {
            // Back-facing
            result = (info.orientation - degrees + FULL_ROTATION_DEGREES) % FULL_ROTATION_DEGREES
        }

        return result
    }

    private fun getOptimalPreviewSize(): Camera.Size? {
        if (cameraWrapper == null) return null

        val sizes: List<Camera.Size>? = activeCameraWrapper.camera.parameters.supportedPreviewSizes

        var width = width
        var height = height

        if (DisplayUtils.getScreenOrientation(context) == Configuration.ORIENTATION_PORTRAIT) {
            val portraitWidth = height
            height = width
            width = portraitWidth
        }

        val targetRatio = width.toDouble() / height.toDouble()

        if (sizes == null) return null

        var optimalSize: Camera.Size? = null
        var minDiff = Double.MAX_VALUE
        val targetHeight = height

        // Try to find an size match aspect ratio and size
        for (size in sizes) {
            val ratio =
                size.width.toDouble() / size.height.toDouble()

            if (abs(x = ratio - targetRatio) > storedAspectTolerance) continue

            val heightDifference = abs(n = size.height - targetHeight).toDouble()

            if (heightDifference < minDiff) {
                optimalSize = size
                minDiff = heightDifference
            }
        }

        // Cannot find the one match the aspect ratio, ignore the requirement
        if (optimalSize == null) {
            minDiff = Double.MAX_VALUE

            for (size in sizes) {
                val heightDifference = abs(n = size.height - targetHeight).toDouble()

                if (heightDifference < minDiff) {
                    optimalSize = size
                    minDiff = heightDifference
                }
            }
        }

        return optimalSize
    }

    /**
     * Enables or disables periodic autofocus for the active preview.
     *
     * Pending autofocus attempts are cancelled when autofocus is disabled.
     * Runtime errors during autofocus cancellation are reported through the
     * error callback without propagating the exception.
     *
     * No action is performed when no camera is attached or the preview is not
     * running.
     *
     * @param isEnabled Whether autofocus should be enabled.
     */
    open fun setAutoFocus(isEnabled: Boolean) {
        if (cameraWrapper != null && previewing) {
            if (isEnabled == autoFocusState) return

            autoFocusState = isEnabled

            if (autoFocusState) {
                if (surfaceCreatedState) {
                    // Check if surface created before using autofocus
                    QRBarcodeLogger.verbose(
                        tag = TAG,
                        message = "Starting autofocus"
                    )
                    safeAutoFocus()
                } else {
                    // Wait 1 sec and then do check again
                    scheduleAutoFocus()
                }
            } else {
                QRBarcodeLogger.verbose(
                    tag = TAG,
                    message = "Cancelling autofocus"
                )

                autoFocusHandler?.removeCallbacks(doAutoFocus)

                try {
                    activeCameraWrapper.camera.cancelAutoFocus()
                    autoFocusErrorReported = false
                } catch (exception: RuntimeException) {
                    if (!autoFocusErrorReported) {
                        autoFocusErrorReported = true
                        onAutoFocusError?.invoke(exception)
                    }
                }
            }
        }
    }

    /**
     * Schedules an autofocus attempt after the configured delay.
     *
     * Any pending attempt is cancelled before scheduling a new one.
     * No attempt is scheduled if the camera is unavailable, the preview is
     * not running, or autofocus is disabled.
     */
    private fun scheduleAutoFocus() {
        val handler = autoFocusHandler ?: return

        handler.removeCallbacks(doAutoFocus)

        if (cameraWrapper != null && previewing && autoFocusState) {
            handler.postDelayed(doAutoFocus, DELAY)
        }
    }

    private inline fun safelyStopCameraAction(action: () -> Unit) {
        try {
            action()
        } catch (exception: RuntimeException) {
            QRBarcodeLogger.error(
                tag = TAG,
                message = exception.toString(),
                throwable = exception
            )
        }
    }
}
