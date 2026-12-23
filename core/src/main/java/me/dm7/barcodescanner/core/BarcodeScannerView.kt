package me.dm7.barcodescanner.core

import android.content.Context
import android.content.res.TypedArray
import android.graphics.Color
import android.graphics.Rect
import android.hardware.Camera
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
import me.dm7.barcodescanner.core.camera.CameraHandlerThread
import me.dm7.barcodescanner.core.camera.CameraPreview
import me.dm7.barcodescanner.core.camera.CameraUtils
import me.dm7.barcodescanner.core.camera.CameraWrapper
import me.dm7.barcodescanner.core.error.ScannerError
import me.dm7.barcodescanner.core.error.ScannerErrorListener
import me.dm7.barcodescanner.core.error.ScannerErrorType
import me.dm7.barcodescanner.core.util.hasCameraPermission
import me.dm7.barcodescanner.core.viewfinder.ViewFinder
import me.dm7.barcodescanner.core.viewfinder.ViewFinderView

private const val NINETY_DEGREES_ROTATION = 90
private const val ROTATION_COUNT_90_DEGREES = 1
private const val ROTATION_COUNT_270_DEGREES = 3
private const val INVALID_CAMERA_ID = -1

/**
 * Base camera scanner view shared by the concrete barcode scanner implementations.
 *
 * This class manages the legacy Android camera lifecycle, preview orientation,
 * viewfinder appearance, flash, autofocus and preview-frame rotation. Applications should use a
 * concrete scanner implementation rather than this abstract base class directly.
 *
 * The camera permission must be granted at runtime before calling [startCamera].
 * Call [stopCamera] when the hosting activity or fragment is paused.
 */
abstract class BarcodeScannerView : FrameLayout, Camera.PreviewCallback {

    private var cameraWrapper: CameraWrapper? = null
    private var preview: CameraPreview? = null
    private var viewFinderView: ViewFinder? = null
    private var framingRectInPreview: Rect? = null
    private var cameraHandlerThread: CameraHandlerThread? = null
    private var openingCameraHandlerThread: CameraHandlerThread? = null
    private var pendingCameraStart: (() -> Unit)? = null
    private var flashState: Boolean? = null
    private var autoFocusState = true
    private var scaleToFillState = true

    private var laserEnabledState = true

    private var storedLaserColor = ContextCompat.getColor(context, R.color.viewfinder_laser)

    private var storedBorderColor = ContextCompat.getColor(context, R.color.viewfinder_border)

    private var storedMaskColor = ContextCompat.getColor(context, R.color.viewfinder_mask)

    private var storedBorderWidth = resources.getInteger(R.integer.viewfinder_border_width)

    private var storedBorderLength = resources.getInteger(R.integer.viewfinder_border_length)

    private var borderCornersRounded = false
    private var storedCornerRadius = 0
    private var squareFinder = false
    private var storedBorderAlpha = 1.0f
    private var storedViewFinderOffset = 0
    private var storedAspectTolerance = 0.1f

    private var scannerErrorListener: ScannerErrorListener? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val activePreview: CameraPreview
        get() = preview ?: throw NullPointerException()

    private val activeViewFinderView: ViewFinder
        get() = viewFinderView ?: throw NullPointerException()

    /**
     * Number of 90-degree rotations required to align camera data with the display.
     *
     * This property is only available after the camera preview has been created.
     *
     * @throws NullPointerException if the camera preview has not been initialized.
     */
    open val rotationCount: Int
        get() {
            val displayOrientation = activePreview.displayOrientation
            return displayOrientation / NINETY_DEGREES_ROTATION
        }

    constructor(context: Context) : super(context) {
        init()
    }

    constructor(
        context: Context,
        attributeSet: AttributeSet?
    ) : super(context, attributeSet) {
        val attributes: TypedArray =
            context.theme.obtainStyledAttributes(
                attributeSet,
                R.styleable.BarcodeScannerView,
                0,
                0
            )

        try {
            setShouldScaleToFill(
                attributes.getBoolean(
                    R.styleable.BarcodeScannerView_shouldScaleToFill,
                    true
                ),
            )

            laserEnabledState = attributes.getBoolean(
                R.styleable.BarcodeScannerView_laserEnabled,
                laserEnabledState
            )

            storedLaserColor = attributes.getColor(
                R.styleable.BarcodeScannerView_laserColor,
                storedLaserColor
            )

            storedBorderColor = attributes.getColor(
                R.styleable.BarcodeScannerView_borderColor,
                storedBorderColor
            )

            storedMaskColor = attributes.getColor(
                R.styleable.BarcodeScannerView_maskColor,
                storedMaskColor
            )

            storedBorderWidth = attributes.getDimensionPixelSize(
                R.styleable.BarcodeScannerView_borderWidth,
                storedBorderWidth
            )

            storedBorderLength = attributes.getDimensionPixelSize(
                R.styleable.BarcodeScannerView_borderLength,
                storedBorderLength
            )

            borderCornersRounded = attributes.getBoolean(
                R.styleable.BarcodeScannerView_roundedCorner,
                borderCornersRounded
            )

            storedCornerRadius = attributes.getDimensionPixelSize(
                R.styleable.BarcodeScannerView_cornerRadius,
                storedCornerRadius
            )

            squareFinder = attributes.getBoolean(
                R.styleable.BarcodeScannerView_squaredFinder,
                squareFinder
            )

            storedBorderAlpha = attributes.getFloat(
                R.styleable.BarcodeScannerView_borderAlpha,
                storedBorderAlpha
            )

            storedViewFinderOffset = attributes.getDimensionPixelSize(
                R.styleable.BarcodeScannerView_finderOffset,
                storedViewFinderOffset
            )
        } finally {
            attributes.recycle()
        }

        init()
    }

    private fun init() {
        viewFinderView = createViewFinderView(context = context)
    }

    /**
     * Rebuilds the camera preview and places the viewfinder overlay above it.
     *
     * This method is part of the scanner's camera infrastructure and should not
     * normally be called directly by applications.
     *
     * @param cameraWrapper Camera wrapper used to initialize the preview.
     *
     * @throws IllegalArgumentException if [createViewFinderView] returns an object
     * that is not also an Android [View].
     */
    fun setupLayout(cameraWrapper: CameraWrapper?) {
        removeAllViews()

        val newPreview = CameraPreview(
            context = context,
            cameraWrapper = cameraWrapper,
            previewCallback = this
        )

        newPreview.onPreviewError = { exception ->
            if (preview === newPreview) {
                try {
                    stopCamera()
                } catch (cleanupException: RuntimeException) {
                    exception.addSuppressed(exception = cleanupException)
                }

                dispatchScannerError(
                    error = ScannerError(
                        type = ScannerErrorType.CAMERA_PREVIEW_FAILED,
                        cause = exception
                    )
                )
            }
        }

        newPreview.onAutoFocusError = { exception ->
            if (preview === newPreview) {
                dispatchScannerError(
                    error = ScannerError(
                        type = ScannerErrorType.CAMERA_AUTOFOCUS_FAILED,
                        cause = exception
                    )
                )
            }
        }

        preview = newPreview

        newPreview.setAspectTolerance(aspectTolerance = storedAspectTolerance)
        newPreview.setShouldScaleToFill(scaleToFill = scaleToFillState)

        if (!scaleToFillState) {
            val relativeLayout = RelativeLayout(context)
            relativeLayout.gravity = Gravity.CENTER
            relativeLayout.setBackgroundColor(Color.BLACK)
            relativeLayout.addView(newPreview)
            addView(relativeLayout)
        } else {
            addView(newPreview)
        }

        val currentViewFinderView = activeViewFinderView
        if (currentViewFinderView is View) {
            addView(currentViewFinderView)
        } else {
            throw IllegalArgumentException(
                "IViewFinder object returned by " +
                        "'createViewFinderView()' should be instance of android.view.View",
            )
        }
    }

    /**
     * Creates the viewfinder overlay displayed above the camera preview.
     *
     * Override this method to provide a custom viewfinder. The returned object must
     * implement [ViewFinder] and must also be an Android [View].
     *
     * This method is called during construction of the scanner view. Overrides
     * must not depend on subclass properties that have not yet been initialized.
     *
     * @param context Context used to create the viewfinder.
     * @return The viewfinder displayed above the camera preview.
     */
    protected open fun createViewFinderView(context: Context): ViewFinder {
        val newViewFinderView = ViewFinderView(context = context)
        newViewFinderView.setBorderColor(borderColor = storedBorderColor)
        newViewFinderView.setLaserColor(laserColor = storedLaserColor)
        newViewFinderView.setLaserEnabled(isEnabled = laserEnabledState)
        newViewFinderView.setBorderStrokeWidth(borderStrokeWidth = storedBorderWidth)
        newViewFinderView.setBorderLineLength(borderLineLength = storedBorderLength)
        newViewFinderView.setMaskColor(maskColor = storedMaskColor)

        newViewFinderView.setBorderCornerRounded(isBorderCornersRounded = borderCornersRounded)
        newViewFinderView.setBorderCornerRadius(borderCornersRadius = storedCornerRadius)
        newViewFinderView.setSquareViewFinder(isSquareViewFinder = squareFinder)
        newViewFinderView.setViewFinderOffset(offset = storedViewFinderOffset)
        newViewFinderView.setBorderAlpha(alpha = storedBorderAlpha)
        return newViewFinderView
    }

    /** Sets the ARGB color used by the animated scanner laser. */
    open fun setLaserColor(laserColor: Int) {
        storedLaserColor = laserColor
        activeViewFinderView.setLaserColor(laserColor = storedLaserColor)
        activeViewFinderView.setupViewFinder()
    }

    /** Sets the ARGB color drawn outside the scanner's framing rectangle. */
    open fun setMaskColor(maskColor: Int) {
        storedMaskColor = maskColor
        activeViewFinderView.setMaskColor(maskColor = storedMaskColor)
        activeViewFinderView.setupViewFinder()
    }

    /** Sets the ARGB color used to draw the framing rectangle border. */
    open fun setBorderColor(borderColor: Int) {
        storedBorderColor = borderColor
        activeViewFinderView.setBorderColor(borderColor = storedBorderColor)
        activeViewFinderView.setupViewFinder()
    }

    /** Sets the framing border stroke width in pixels. */
    open fun setBorderStrokeWidth(borderStrokeWidth: Int) {
        storedBorderWidth = borderStrokeWidth
        activeViewFinderView.setBorderStrokeWidth(borderStrokeWidth = storedBorderWidth)
        activeViewFinderView.setupViewFinder()
    }

    /** Sets the length of each framing border corner in pixels. */
    open fun setBorderLineLength(borderLineLength: Int) {
        storedBorderLength = borderLineLength
        activeViewFinderView.setBorderLineLength(borderLineLength = storedBorderLength)
        activeViewFinderView.setupViewFinder()
    }

    /** Enables or disables the animated scanner laser. */
    open fun setLaserEnabled(isLaserEnabled: Boolean) {
        laserEnabledState = isLaserEnabled
        activeViewFinderView.setLaserEnabled(isEnabled = laserEnabledState)
        activeViewFinderView.setupViewFinder()
    }

    /** Enables or disables rounded joins on the framing border corners. */
    open fun setIsBorderCornerRounded(isBorderCornerRounded: Boolean) {
        borderCornersRounded = isBorderCornerRounded
        activeViewFinderView.setBorderCornerRounded(isBorderCornersRounded = borderCornersRounded)
        activeViewFinderView.setupViewFinder()
    }

    /** Sets the framing border corner radius in pixels. */
    open fun setBorderCornerRadius(borderCornerRadius: Int) {
        storedCornerRadius = borderCornerRadius
        activeViewFinderView.setBorderCornerRadius(borderCornersRadius = storedCornerRadius)
        activeViewFinderView.setupViewFinder()
    }

    /** Selects whether the framing rectangle should use a square aspect ratio. */
    open fun setSquareViewFinder(isSquareViewFinder: Boolean) {
        squareFinder = isSquareViewFinder
        activeViewFinderView.setSquareViewFinder(isSquareViewFinder = squareFinder)
        activeViewFinderView.setupViewFinder()
    }

    /**
     * Sets the framing border opacity.
     *
     * The expected range is `0.0f` for fully transparent to `1.0f` for fully opaque.
     * Values are not validated by this method.
     */
    open fun setBorderAlpha(borderAlpha: Float) {
        storedBorderAlpha = borderAlpha
        activeViewFinderView.setBorderAlpha(alpha = storedBorderAlpha)
        activeViewFinderView.setupViewFinder()
    }

    /**
     * Opens the camera identified by [cameraId] on a background thread.
     *
     * The consuming application is responsible for requesting and granting the
     * camera permission before calling this method.
     *
     * If the permission is not granted, an [IllegalStateException] is thrown.
     *
     * If a camera session is already active or starting, the request is ignored.
     * Call [stopCamera] before opening a different camera.
     *
     * If the requested camera is unavailable, a CAMERA_UNAVAILABLE error is
     * dispatched. Other camera-opening failures are reported as CAMERA_OPEN_FAILED.
     *
     * If a previous camera-opening operation is still completing after its
     * session was stopped, the new request is deferred until that operation
     * has finished.
     *
     * @param cameraId Identifier of the camera to open, or `-1` for the system default.
     *
     * @throws IllegalStateException if the camera permission has not been granted.
     */
    open fun startCamera(cameraId: Int) {
        check(value = context.hasCameraPermission()) {
            "Camera permission is required to start the scanner."
        }

        if (cameraHandlerThread != null) return

        if (openingCameraHandlerThread != null) {
            pendingCameraStart = {
                startCamera(cameraId = cameraId)
            }
            return
        }

        val currentCameraHandlerThread = CameraHandlerThread(scannerView = this)

        cameraHandlerThread = currentCameraHandlerThread
        openingCameraHandlerThread = currentCameraHandlerThread

        currentCameraHandlerThread.startCamera(cameraId = cameraId)
    }

    /**
     * Receives an asynchronously opened camera and initializes its preview.
     *
     * Stored flash and autofocus settings are applied when the camera is available.
     * A camera error callback is registered to monitor runtime camera failures.
     *
     * If initialization fails with a runtime exception, camera cleanup is attempted
     * and a [ScannerErrorType.SCANNER_SETUP_FAILED] error is dispatched to the registered listener.
     *
     * This method is part of the scanner's camera infrastructure and should not
     * normally be called directly by applications.
     *
     * @param cameraWrapper Camera wrapper to initialize, or `null` if unavailable.
     */
    open fun setupCameraPreview(cameraWrapper: CameraWrapper?) {
        this.cameraWrapper = cameraWrapper

        if (cameraWrapper == null) return

        try {
            cameraWrapper.camera.setErrorCallback { errorCode, camera ->
                mainHandler.post {
                    if (this.cameraWrapper?.camera !== camera) {
                        return@post
                    }

                    val exception = IllegalStateException(
                        "Camera runtime error: $errorCode"
                    )

                    try {
                        stopCamera()
                    } catch (cleanupException: RuntimeException) {
                        exception.addSuppressed(exception = cleanupException)
                    }

                    dispatchScannerError(
                        error = ScannerError(
                            type = ScannerErrorType.CAMERA_RUNTIME_FAILED,
                            cause = exception
                        )
                    )
                }
            }

            setupLayout(cameraWrapper = cameraWrapper)
            activeViewFinderView.setupViewFinder()

            val currentFlashState = flashState
            if (currentFlashState != null) {
                setFlash(isEnabled = currentFlashState)
            }

            setAutoFocus(isEnabled = autoFocusState)
        } catch (exception: RuntimeException) {
            try {
                stopCamera()
            } catch (cleanupException: RuntimeException) {
                exception.addSuppressed(exception = cleanupException)
            }

            dispatchScannerError(
                error = ScannerError(
                    type = ScannerErrorType.SCANNER_SETUP_FAILED,
                    cause = exception
                )
            )
        }
    }

    /**
     * Opens the preferred available camera on a background thread.
     *
     * A back-facing camera is preferred. If none exists, another available camera
     * is selected.
     *
     * If no camera is available or camera enumeration fails, a [ScannerErrorType.CAMERA_UNAVAILABLE]
     * error is dispatched to the registered listener.
     *
     * The camera permission must already be granted.
     *
     * If a camera session is already active or starting, the request is ignored.
     *
     * If a previous camera-opening operation is still completing after its
     * session was stopped, the new request is deferred until that operation
     * has finished.
     *
     * @throws IllegalStateException if the camera permission has not been granted.
     */
    open fun startCamera() {
        check(value = context.hasCameraPermission()) {
            "Camera permission is required to start the scanner."
        }

        if (cameraHandlerThread != null) return

        if (openingCameraHandlerThread != null) {
            pendingCameraStart = {
                startCamera()
            }
            return
        }

        val cameraId = try {
            CameraUtils.getDefaultCameraId()
        } catch (exception: RuntimeException) {
            dispatchScannerError(
                error = ScannerError(
                    type = ScannerErrorType.CAMERA_UNAVAILABLE,
                    cause = exception
                )
            )
            return
        }

        if (cameraId == INVALID_CAMERA_ID) {
            dispatchScannerError(
                error = ScannerError(
                    type = ScannerErrorType.CAMERA_UNAVAILABLE
                )
            )
            return
        }

        startCamera(cameraId = cameraId)
    }

    /**
     * Stops the camera preview, releases the active camera and requests
     * termination of the camera handler thread.
     *
     * The camera error callback is unregistered before releasing the camera.
     * Resource cleanup is attempted even if a previous operation throws an
     * exception.
     *
     * Call this method when the hosting activity or fragment is paused.
     *
     * Pending camera-start requests are cancelled. Camera-opening operations
     * already in progress are allowed to finish so their results can be
     * processed and any opened camera can be released.
     *
     * @throws RuntimeException if an error occurs while stopping or releasing the camera.
     */
    open fun stopCamera() {
        val currentCameraWrapper = cameraWrapper
        val currentPreview = preview
        val currentCameraHandlerThread = cameraHandlerThread

        cameraWrapper = null
        preview = null
        cameraHandlerThread = null
        framingRectInPreview = null
        pendingCameraStart = null

        try {
            currentPreview?.stopCameraPreview()
        } finally {
            try {
                currentPreview?.setCamera(
                    cameraWrapper = null,
                    previewCallback = null
                )
            } finally {
                try {
                    currentCameraWrapper?.camera?.setErrorCallback(null)
                } finally {
                    try {
                        currentCameraWrapper?.camera?.release()
                    } finally {
                        currentCameraHandlerThread?.quitSafely()
                    }
                }
            }
        }
    }

    /**
     * Stops the camera preview without releasing the camera.
     *
     * The preview can subsequently be restarted by the scanner implementation.
     */
    open fun stopCameraPreview() {
        preview?.stopCameraPreview()
    }

    /**
     * Restarts the camera preview using the currently opened camera.
     *
     * Concrete scanner implementations use this method when scanning resumes after
     * delivering a result.
     */
    protected open fun resumeCameraPreview() {
        preview?.showCameraPreview()
    }

    /**
     * Maps the viewfinder's framing rectangle into camera-preview coordinates.
     *
     * The calculated rectangle is cached for subsequent preview frames.
     * The cached rectangle is cleared when [stopCamera] is called.
     *
     * @param previewWidth Width of the camera preview in pixels.
     * @param previewHeight Height of the camera preview in pixels.
     *
     * @return The framing rectangle in preview pixels, or `null` if the viewfinder
     * has not been laid out or has no valid dimensions.
     */
    @Synchronized
    open fun getFramingRectInPreview(
        previewWidth: Int,
        previewHeight: Int
    ): Rect? {
        if (framingRectInPreview == null) {
            val currentViewFinderView = activeViewFinderView
            val framingRect = currentViewFinderView.getFramingRect()
            val viewFinderViewWidth = currentViewFinderView.getWidth()
            val viewFinderViewHeight = currentViewFinderView.getHeight()

            if (framingRect == null || viewFinderViewWidth == 0 || viewFinderViewHeight == 0) {
                return null
            }

            val rect = Rect(framingRect)

            if (previewWidth < viewFinderViewWidth) {
                rect.left = rect.left * previewWidth / viewFinderViewWidth
                rect.right = rect.right * previewWidth / viewFinderViewWidth
            }

            if (previewHeight < viewFinderViewHeight) {
                rect.top = rect.top * previewHeight / viewFinderViewHeight
                rect.bottom = rect.bottom * previewHeight / viewFinderViewHeight
            }

            framingRectInPreview = rect
        }

        return framingRectInPreview
    }

    /**
     * Enables or disables torch mode.
     *
     * The requested state is remembered and applied when the camera becomes
     * available. No action is performed if the active camera does not support flash.
     */
    open fun setFlash(isEnabled: Boolean) {
        flashState = isEnabled

        val currentCameraWrapper = cameraWrapper
        if (
            currentCameraWrapper != null &&
            CameraUtils.isFlashSupported(camera = currentCameraWrapper.camera)
        ) {
            val parameters = currentCameraWrapper.camera.parameters

            if (isEnabled) {
                val flashMode = parameters.flashMode ?: throw NullPointerException()

                if (flashMode == Camera.Parameters.FLASH_MODE_TORCH) return

                parameters.flashMode = Camera.Parameters.FLASH_MODE_TORCH
            } else {
                val flashMode = parameters.flashMode ?: throw NullPointerException()

                if (flashMode == Camera.Parameters.FLASH_MODE_OFF) return

                parameters.flashMode = Camera.Parameters.FLASH_MODE_OFF
            }

            currentCameraWrapper.camera.parameters = parameters
        }
    }

    /**
     * Returns whether the active camera is currently using torch mode.
     *
     * @return `false` if no camera is active or flash is not supported.
     */
    open fun getFlash(): Boolean {
        val currentCameraWrapper = cameraWrapper

        if (
            currentCameraWrapper != null &&
            CameraUtils.isFlashSupported(camera = currentCameraWrapper.camera)
        ) {
            val parameters = currentCameraWrapper.camera.parameters
            val flashMode = parameters.flashMode ?: throw NullPointerException()

            return flashMode == Camera.Parameters.FLASH_MODE_TORCH
        }

        return false
    }

    /**
     * Toggles torch mode on the active camera.
     *
     * No action is performed if no camera is active or flash is not supported.
     */
    open fun toggleFlash() {
        val currentCameraWrapper = cameraWrapper

        if (
            currentCameraWrapper != null &&
            CameraUtils.isFlashSupported(camera = currentCameraWrapper.camera)
        ) {
            val parameters = currentCameraWrapper.camera.parameters
            val flashMode = parameters.flashMode ?: throw NullPointerException()

            if (flashMode == Camera.Parameters.FLASH_MODE_TORCH) {
                parameters.flashMode = Camera.Parameters.FLASH_MODE_OFF
            } else {
                parameters.flashMode = Camera.Parameters.FLASH_MODE_TORCH
            }

            currentCameraWrapper.camera.parameters = parameters
        }
    }

    /**
     * Enables or disables autofocus.
     *
     * The requested state is remembered and applied when the camera preview becomes
     * available.
     */
    open fun setAutoFocus(isEnabled: Boolean) {
        autoFocusState = isEnabled
        preview?.setAutoFocus(isEnabled = isEnabled)
    }

    /**
     * Selects whether the camera preview should fill its parent.
     *
     * When enabled, part of the preview may be cropped to preserve its aspect ratio.
     * When disabled, the complete preview is centered with unused space shown in
     * black. Call this method before starting the camera.
     */
    open fun setShouldScaleToFill(shouldScaleToFill: Boolean) {
        scaleToFillState = shouldScaleToFill
    }

    /**
     * Sets the maximum aspect-ratio difference accepted when selecting a camera
     * preview size.
     *
     * If no supported size falls within this tolerance, the size with the closest
     * height is used. Call this method before starting the camera.
     */
    open fun setAspectTolerance(aspectTolerance: Float) {
        storedAspectTolerance = aspectTolerance
    }

    /**
     * Rotates the luminance portion of camera preview data according to the
     * current display orientation.
     *
     * When [rotationCount] is `1` or `3`, the luminance bytes are rotated.
     * The remaining bytes are not preserved during rotation.
     *
     * This method is intended for luminance-based barcode decoding rather than
     * full-color image processing.
     *
     * @param data Raw camera preview data, or `null` if unavailable.
     * @param camera Camera providing the preview dimensions.
     *
     * @return The rotated preview data when [rotationCount] is `1` or `3`, the
     * original data for any other rotation count, or `null` when the supplied data
     * is `null` and no rotation is applied.
     *
     * @throws NullPointerException if [camera] is `null`, or if [data] is `null`
     * when rotation is required.
     */
    open fun getRotatedData(
        data: ByteArray?,
        camera: Camera?,
    ): ByteArray? {
        val activeCamera = camera ?: throw NullPointerException()
        val parameters = activeCamera.parameters
        val size = parameters.previewSize
        var width = size.width
        var height = size.height
        var previewData = data

        val rotations = rotationCount

        if (
            rotations == ROTATION_COUNT_90_DEGREES ||
            rotations == ROTATION_COUNT_270_DEGREES
        ) {
            for (rotationIndex in 0 until rotations) {
                val currentData = previewData ?: throw NullPointerException()

                val rotatedData = ByteArray(currentData.size)

                for (row in 0 until height) {
                    for (column in 0 until width) {
                        rotatedData[
                            column * height + height - row - 1
                        ] = currentData[column + row * width]
                    }
                }

                previewData = rotatedData

                val previousWidth = width
                width = height
                height = previousWidth
            }
        }

        return previewData
    }

    /**
     * Sets the listener used to receive scanner errors.
     *
     * Error callbacks are delivered on the Android main thread.
     * Passing `null` removes the current listener.
     *
     * @param listener Listener to receive scanner errors, or `null` to remove it.
     */
    open fun setScannerErrorListener(listener: ScannerErrorListener?) {
        scannerErrorListener = listener
    }

    /**
     * Dispatches a scanner error to the registered listener on the main thread.
     *
     * If called from the main thread, the error is delivered immediately.
     * Otherwise, the callback is posted to the main thread.
     *
     * If no listener is registered, the error is not delivered.
     *
     * @param error Error to dispatch.
     */
    internal fun dispatchScannerError(error: ScannerError) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            scannerErrorListener?.onError(error)
        } else {
            mainHandler.post {
                scannerErrorListener?.onError(error)
            }
        }
    }

    /**
     * Checks whether [thread] is the currently active camera handler thread.
     *
     * The comparison uses reference identity to ensure that asynchronous camera
     * results belong to the current scanner session.
     *
     * @param thread Camera handler thread to check.
     *
     * @return `true` if [thread] is the current handler thread, `false` otherwise.
     */
    internal fun isCameraHandlerThreadActive(
        thread: CameraHandlerThread
    ): Boolean = cameraHandlerThread === thread

    /**
     * Marks a camera-opening operation as completed.
     *
     * If the completed operation belongs to the pending opening thread,
     * any deferred camera-start request is executed after the previous
     * camera result has been processed.
     *
     * @param thread Camera handler thread that completed the opening operation.
     */
    internal fun onCameraOpenFinished(thread: CameraHandlerThread) {
        if (openingCameraHandlerThread !== thread) return

        openingCameraHandlerThread = null

        val pendingStart = pendingCameraStart
        pendingCameraStart = null

        if (cameraHandlerThread == null) {
            pendingStart?.invoke()
        }
    }
}
