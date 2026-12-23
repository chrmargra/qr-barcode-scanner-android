# Android QR / Barcode Scanner Library

> This repository is a maintained fork of the original [dm77/barcodescanner](https://github.com/dm77/barcodescanner) project.

The original project was archived on July 1, 2020 and is no longer maintained by its original author. This fork keeps the library available and usable with newer Android tooling, dependencies, and build environments.

All original credits, copyright notices, and license terms are preserved. This fork remains based on the original `dm77/barcodescanner` project and continues to follow the Apache License 2.0 terms that apply to the original code.

## Table of Contents

- [Maintenance status](#maintenance-status)
- [Original project status](#original-project-status)
- [Introduction](#introduction)
- [Version 4.0.0](#version-400)
- [Changelog](./CHANGELOG.md)
- [Version catalogs with Maven Central](#version-catalogs-with-maven-central)
- [ZXing Screenshots](#zxing-screenshots)
- [ZBar Screenshots](#zbar-screenshots)
- [ZXing](#zxing)
  - [Installation](#installation)
  - [Simple Usage](#simple-usage)
  - [Error Handling](#error-handling)
  - [QR Code Generation](#qr-code-generation)
  - [Advanced Usage](#advanced-usage)
- [ZBar](#zbar)
  - [Installation](#installation-1)
  - [Simple Usage](#simple-usage-1)
  - [Error Handling](#error-handling-1)
  - [Advanced Usage](#advanced-usage-1)
- [Rebuilding ZBar Libraries](#rebuilding-zbar-libraries)
- [Credits](#credits)
- [Contributors](#contributors)
- [License](#license)

## Maintenance status

This fork is maintained primarily for my own Android projects, but the repository is public so others may clone it, inspect it, or use it under the terms of the original license.

## Original project status

The original `dm77/barcodescanner` project was archived on July 1, 2020 and is no longer maintained by its original author.

<details>
<summary>Original archive notice</summary>

**July 1, 2020**

This project is no longer maintained. When I first started this project in late 2013 there were very few libraries to help with barcode scanning on Android. But the situation today is much different. We have lots of great libraries based on ZXing and there is also barcode scanning API in Google's MLKit (https://github.com/googlesamples/mlkit). So given the options I have decided to stop working on this project.

</details>

Introduction
============

An Android library project that provides easy-to-use and extensible barcode scanner views based on ZXing and ZBar. The ZXing module also provides QR code bitmap generation. The library is available through Maven Central and retains the original `me.dm7.barcodescanner` package names. It uses the legacy Android Camera API and requires Android 8.0 (API 26) or higher.

For detailed API reference documentation, see the [API Documentation](https://chrmargra.github.io/qr-barcode-scanner-android/).

Version 4.0.0
=============

[Version 4.0.0](https://github.com/chrmargra/qr-barcode-scanner-android/releases/tag/v4.0.0) is published to **Maven Central** as separate `core`, `zxing`, and `zbar` artifacts. Each scanner engine brings in `core` transitively, so consumers only need to add the engine they want. The release includes updated scanner error reporting, improved camera lifecycle handling, and refreshed documentation.

**Breaking change — camera permission ownership:** the library no longer declares or requests `android.permission.CAMERA`. Consuming applications must declare the permission in their own `AndroidManifest.xml` and request it at runtime before calling `startCamera()`. Starting without permission throws `IllegalStateException`. Camera initialization and runtime failures are reported through `ScannerErrorListener` (see the ZXing and ZBar error-handling sections below).

See [CHANGELOG.md](./CHANGELOG.md) for the full release history and migration notes.

Version catalogs with Maven Central
===================================

You can use a direct Maven dependency in `build.gradle.kts` (shown in each installation section), or add aliases to your application's existing `gradle/libs.versions.toml`:

```toml
[versions]
qrBarcodeScanner = "4.0.0"

[libraries]
qrbarcodescanner-zxing = { module = "io.github.chrmargra.qrbarcodescanner:zxing", version.ref = "qrBarcodeScanner" }
qrbarcodescanner-zbar = { module = "io.github.chrmargra.qrbarcodescanner:zbar", version.ref = "qrBarcodeScanner" }
```

Then use the alias for your preferred engine in the application's `build.gradle.kts`:

```kotlin
dependencies {
    implementation(libs.qrbarcodescanner.zxing)
    // Or, for ZBar instead:
    implementation(libs.qrbarcodescanner.zbar)
}
```

For more information, see the [Gradle version catalog documentation](https://docs.gradle.org/current/userguide/version_catalogs.html).

ZXing Screenshots
===========
<p align="center">
    <img src="./screenshots/zxing_main_activity.png" width="200" />
    <img src="./screenshots/zxing_scanner.png" width="200" />
    <img src="./screenshots/zxing_scan_results.png" width="200" />
    <img src="./screenshots/zxing_create_qr_code.png" width="200" />
</p>

ZBar Screenshots
===========
<p align="center">
    <img src="./screenshots/zbar_main_activity.png" width="200" />
    <img src="./screenshots/zbar_scanner.png" width="200" />
    <img src="./screenshots/zbar_scan_results.png" width="200" />
</p>

ZXing
=====

Installation
------------

Ensure the consuming application's `settings.gradle.kts` includes Maven Central in its dependency repositories (merge this into your existing repository configuration):

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

Add the **ZXing** artifact to the app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("io.github.chrmargra.qrbarcodescanner:zxing:4.0.0")
}
```

Alternatively, add the dependency to your `gradle/libs.versions.toml`:

```toml
[versions]
qrBarcodeScanner = "4.0.0"

[libraries]
qrbarcodescanner-zxing = { module = "io.github.chrmargra.qrbarcodescanner:zxing", version.ref = "qrBarcodeScanner" }
```

Then reference it in your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation(libs.qrbarcodescanner.zxing)
}
```

**Camera permission:** the library does not declare or request `CAMERA`. Add this to your application's `AndroidManifest.xml`:

```xml
<uses-permission android:name="android.permission.CAMERA" />
```

Request the camera permission at runtime **before** calling `startCamera()`. Without it, `startCamera()` throws `IllegalStateException` instead of sending a `ScannerError` callback. If scanning is optional, you may also mark camera hardware as optional in your manifest:

```xml
<uses-feature
    android:name="android.hardware.camera.any"
    android:required="false" />
```

If the entire app requires camera hardware, configure the feature requirement accordingly.

Simple Usage
------------

1.) Declare `CAMERA` in the app manifest and request the permission at runtime before starting the scanner. This example uses AndroidX's Activity Result API; ensure that your app already includes the appropriate AndroidX Activity and Core dependencies.

2.) A basic Activity that requests permission, handles decoded results, and releases the camera when paused:

```kotlin
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.zxing.Result
import me.dm7.barcodescanner.core.error.ScannerErrorType
import me.dm7.barcodescanner.zxing.ResultHandler
import me.dm7.barcodescanner.zxing.ZXingScannerView

private const val TAG = "SimpleZXingScannerActivity"

class SimpleScannerActivity : ComponentActivity(), ResultHandler {

    private lateinit var scannerView: ZXingScannerView
    private var resumed = false

    private val requestCameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && resumed) {
                startScanner()
            } else if (!granted) {
                Log.w(TAG, "Camera permission was denied")
                // Explain that the camera permission is required for scanning.
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        scannerView = ZXingScannerView(this).apply {
            setScannerErrorListener { error ->
                when (error.type) {
                    ScannerErrorType.CAMERA_AUTOFOCUS_FAILED ->
                        Log.w(TAG, "Autofocus failed", error.cause)

                    ScannerErrorType.CAMERA_UNAVAILABLE,
                    ScannerErrorType.CAMERA_OPEN_FAILED,
                    ScannerErrorType.CAMERA_PREVIEW_FAILED,
                    ScannerErrorType.SCANNER_SETUP_FAILED,
                    ScannerErrorType.CAMERA_RUNTIME_FAILED -> {
                        Log.e(TAG, "Camera/scanner error: ${error.type}", error.cause)
                        // Display an error message or offer a retry.
                    }
                }
            }
        }
        setContentView(scannerView)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (hasCameraPermission()) {
            startScanner()
        } else {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startScanner() {
        scannerView.setResultHandler(this)
        try {
            scannerView.startCamera()
        } catch (exception: IllegalStateException) {
            Log.e(TAG, "Camera permission is required", exception)
        }
    }

    override fun onPause() {
        resumed = false
        try {
            scannerView.stopCamera()
        } catch (exception: RuntimeException) {
            Log.e(TAG, "Failed to stop camera", exception)
        }
        super.onPause()
    }

    override fun handleResult(rawResult: Result) {
        Log.d(TAG, "Result: ${rawResult.text}")
        Log.d(TAG, "Format: ${rawResult.barcodeFormat}")

        // Scan another code if needed:
        // scannerView.resumeCameraPreview(this)
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
}
```

A successful scan stops the preview and clears the result handler. Call `resumeCameraPreview(this)` in `handleResult()` only when you want to scan again. Call `stopCamera()` when the Activity or Fragment pauses.

See [MainActivity.kt](./zxing-sample/src/main/java/me/dm7/barcodescanner/zxing/sample/MainActivity.kt) for a sample project, and the full [zxing-sample](./zxing-sample) app for additional usage.

Error Handling
--------------

`ZXingScannerView` inherits `setScannerErrorListener(listener)` from `BarcodeScannerView`. Register it **before starting the camera**. Its callbacks are delivered on the **Android main thread**. `ScannerError` provides `type: ScannerErrorType` and an optional `cause: Throwable?`. Pass `null` to `setScannerErrorListener(null)` to remove the listener.

| `ScannerErrorType` | Meaning | Suggested response |
| --- | --- | --- |
| `CAMERA_UNAVAILABLE` | No camera is available or the requested camera ID is invalid. | Inform the user or select another camera. |
| `CAMERA_OPEN_FAILED` | Opening the requested camera failed. | Show an error and offer a retry. |
| `CAMERA_PREVIEW_FAILED` | Camera preview setup or startup failed. | Stop scanning and offer to restart. |
| `CAMERA_AUTOFOCUS_FAILED` | Starting or cancelling autofocus failed. | Usually nonfatal; show a warning if necessary. |
| `SCANNER_SETUP_FAILED` | Scanner infrastructure initialization failed. | Show an error and avoid continuing the failed session. |
| `CAMERA_RUNTIME_FAILED` | The camera reported a failure while in use. | Inform the user and offer to restart scanning. |

**Important distinctions:**

- A missing camera permission throws `IllegalStateException` **synchronously** from `startCamera()`; it is **not** delivered to `ScannerErrorListener`.
- Barcode decoding failures or an unreadable frame are **not necessarily** scanner infrastructure errors; no barcode may simply mean scanning continues.
- The listener is intended for camera/scanner errors, not for successful scan results. Results are delivered through `ResultHandler.handleResult()`.
- Error callbacks may fire after a camera operation is attempted asynchronously. Avoid assuming that `startCamera()` opens the camera immediately.

QR Code Generation
------------------

The ZXing artifact can generate QR code bitmaps without requiring an Android `Context`.

```kotlin
import me.dm7.barcodescanner.zxing.encoder.QRCodeEncoder

val bitmap = QRCodeEncoder.encodeQRCode(value = "https://example.com")

imageView.setImageBitmap(bitmap)
```

By default, the generated QR code uses:

- A requested resolution of `500 × 500` pixels.
- Black QR code modules.
- A white background.
- `Bitmap.Config.RGB_565`.

The resolution and colors can be customized:

```kotlin
import android.graphics.Color
import me.dm7.barcodescanner.zxing.encoder.QRCodeEncoder

val bitmap = QRCodeEncoder.encodeQRCode(
    value = "https://example.com",
    resolution = 800,
    foregroundColor = Color.BLUE,
    backgroundColor = Color.WHITE
)
```

The method returns a non-null `Bitmap`. `value` must be nonempty and contain **at most 100 UTF-16 code units** (`String.length`), and `resolution` must be greater than zero. The requested size is a minimum: ZXing may produce a larger square bitmap when required. Invalid input throws `IllegalArgumentException`; encoding problems may throw `WriterException`:

```kotlin
import com.google.zxing.WriterException
import me.dm7.barcodescanner.zxing.encoder.QRCodeEncoder

try {
    val bitmap = QRCodeEncoder.encodeQRCode(value = value)

    imageView.setImageBitmap(bitmap)
} catch (exception: IllegalArgumentException) {
    // The value is empty, exceeds 100 UTF-16 code units, or resolution is invalid.
} catch (exception: WriterException) {
    // ZXing could not encode the supplied value.
}
```

Because the bitmap uses `Bitmap.Config.RGB_565`, alpha transparency is not preserved and color precision can be reduced.

Please take a look at [QRCodeGeneratorActivity.kt](./zxing-sample/src/main/java/me/dm7/barcodescanner/zxing/sample/qrcodegenerator/QRCodeGeneratorActivity.kt) for a complete working example of QR code generation.

Advanced Usage
--------------

Take a look at the [FullScannerActivity.kt](./zxing-sample/src/main/java/me/dm7/barcodescanner/zxing/sample/fullscanner/FullScannerActivity.kt) or [FullScannerFragment.kt](./zxing-sample/src/main/java/me/dm7/barcodescanner/zxing/sample/fullscanner/FullScannerFragment.kt) classes to get an idea of advanced usage.  

Interesting methods on the ZXingScannerView include:

```kotlin
// Toggle flash:
fun setFlash(isEnabled: Boolean)

// Toggle autofocus:
fun setAutoFocus(isEnabled: Boolean)

// Specify interested barcode formats:
fun setFormats(formats: List<BarcodeFormat>?)

// Specify the cameraId to start with:
fun startCamera(cameraId: Int)
```

Specify front-facing or rear-facing cameras by using `startCamera(cameraId)` with a device-specific camera identifier. `startCamera()` prefers a back-facing camera. Both require camera permission.

`setFormats(null)` restores `ZXingScannerView.ALL_FORMATS`. Passing an empty list **does not disable decoding** in ZXing: its reader falls back to default formats. The default list is mutable; avoid modifying the shared list unless you deliberately want to change it.

On some older HUAWEI devices (for example, P9 and P10), the default preview-size selection may cause scanning issues. If needed, try increasing the aspect-ratio tolerance:

```kotlin
// This parameter helps improve camera preview behavior on some HUAWEI devices.
scannerView?.setAspectTolerance(0.5f)
```

Supported Formats:

```kotlin
BarcodeFormat.UPC_A
BarcodeFormat.UPC_E
BarcodeFormat.EAN_13
BarcodeFormat.EAN_8
BarcodeFormat.RSS_14
BarcodeFormat.CODE_39
BarcodeFormat.CODE_93
BarcodeFormat.CODE_128
BarcodeFormat.ITF
BarcodeFormat.CODABAR
BarcodeFormat.QR_CODE
BarcodeFormat.DATA_MATRIX
BarcodeFormat.PDF_417
BarcodeFormat.AZTEC
BarcodeFormat.MAXICODE
BarcodeFormat.RSS_EXPANDED
BarcodeFormat.UPC_EAN_EXTENSION
```

ZBar
====

Installation
------------

Ensure the consuming application's `settings.gradle.kts` includes Maven Central in its dependency repositories (merge this into your existing repository configuration):

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
```

Add the **ZBar** artifact to your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation("io.github.chrmargra.qrbarcodescanner:zbar:4.0.0")
}
```

Alternatively, add the dependency to your `gradle/libs.versions.toml`:

```toml
[versions]
qrBarcodeScanner = "4.0.0"

[libraries]
qrbarcodescanner-zbar = { module = "io.github.chrmargra.qrbarcodescanner:zbar", version.ref = "qrBarcodeScanner" }
```

Then reference it in your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation(libs.qrbarcodescanner.zbar)
}
```

As with ZXing, the application **must declare and request its own camera permission**:

```xml
<uses-permission android:name="android.permission.CAMERA" />
```

Request permission at runtime before invoking `startCamera()`. Without it, the call throws `IllegalStateException`; this permission failure is not sent to `ScannerErrorListener`. If camera hardware is optional in your app, you may use the following manifest declaration:

```xml
<uses-feature
    android:name="android.hardware.camera.any"
    android:required="false" />
```

**Native compatibility:** ZBar bundles legacy native `.so` files. Availability depends on device ABI, and **16 KB memory page compatibility has not been verified**. Native library loading failures, such as `UnsatisfiedLinkError`, may occur before camera initialization and are not reported through the regular scanner error listener. Test ZBar on your supported devices.

Simple Usage
------------

1.) Declare `CAMERA` in your own manifest and request runtime camera permission before scanning. The sample below uses AndroidX's Activity Result API.

2.) A basic ZBar Activity with permission handling, barcode results, and camera/scanner errors:

```kotlin
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import me.dm7.barcodescanner.core.error.ScannerErrorType
import me.dm7.barcodescanner.zbar.Result
import me.dm7.barcodescanner.zbar.ResultHandler
import me.dm7.barcodescanner.zbar.ZBarScannerView

private const val TAG = "SimpleZBarScannerActivity"

class SimpleScannerActivity : ComponentActivity(), ResultHandler {

    private lateinit var scannerView: ZBarScannerView
    private var resumed = false

    private val requestCameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && resumed) {
                startScanner()
            } else if (!granted) {
                Log.w(TAG, "Camera permission was denied")
                // Explain that the camera permission is required for scanning.
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        scannerView = ZBarScannerView(this).apply {
            setScannerErrorListener { error ->
                when (error.type) {
                    ScannerErrorType.CAMERA_AUTOFOCUS_FAILED ->
                        Log.w(TAG, "Autofocus failed", error.cause)

                    ScannerErrorType.CAMERA_UNAVAILABLE,
                    ScannerErrorType.CAMERA_OPEN_FAILED,
                    ScannerErrorType.CAMERA_PREVIEW_FAILED,
                    ScannerErrorType.SCANNER_SETUP_FAILED,
                    ScannerErrorType.CAMERA_RUNTIME_FAILED -> {
                        Log.e(TAG, "Camera/scanner error: ${error.type}", error.cause)
                        // Display an error message or offer a retry.
                    }
                }
            }
        }
        setContentView(scannerView)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (hasCameraPermission()) {
            startScanner()
        } else {
            requestCameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startScanner() {
        scannerView.setResultHandler(this)
        try {
            scannerView.startCamera()
        } catch (exception: IllegalStateException) {
            Log.e(TAG, "Camera permission is required", exception)
        }
    }

    override fun onPause() {
        resumed = false
        try {
            scannerView.stopCamera()
        } catch (exception: RuntimeException) {
            Log.e(TAG, "Failed to stop camera", exception)
        }
        super.onPause()
    }

    override fun handleResult(rawResult: Result) {
        // ZBar results may contain null contents or a null/unknown format.
        val contents = rawResult.contents
        if (contents.isNullOrEmpty()) {
            Log.w(TAG, "No usable decoded data")
            scannerView.resumeCameraPreview(this)
            return
        }

        Log.d(TAG, "Result: $contents")
        Log.d(TAG, "Format: ${rawResult.barcodeFormat?.name ?: "unknown"}")

        // Scan another code if needed:
        // scannerView.resumeCameraPreview(this)
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
}
```

A result stops the preview. Only call `resumeCameraPreview(this)` when you want to continue scanning. In contrast with ZXing, ZBar's `Result.contents` and `Result.barcodeFormat` are nullable; `BarcodeFormat.NONE` means an unrecognized format ID, while `BarcodeFormat.PARTIAL` represents an intermediate decoding state rather than a complete barcode format.

See [MainActivity.kt](./zbar-sample/src/main/java/me/dm7/barcodescanner/zbar/sample/MainActivity.kt) and the [zbar-sample](./zbar-sample) project for complete examples.

Error Handling
--------------

ZBar uses the **same `ScannerErrorListener` and six `ScannerErrorType` values** as ZXing (see the [ZXing error handling table](#error-handling)). Register the listener before starting the camera; callbacks arrive on the main thread. The example above handles autofocus failures separately from camera opening, preview, setup, and runtime failures.

```kotlin
scannerView.setScannerErrorListener { error ->
    Log.e("ZBarScanner", "Scanner error: ${error.type}", error.cause)
    // Handle error.type; error.cause may be null.
}
```

The `CAMERA` permission check is **synchronous** and throws `IllegalStateException` if missing; this does not trigger an error callback. **Native ZBar loading errors** (such as `UnsatisfiedLinkError`) are also outside the normal scanner error listener. Errors during decoding a camera frame may be logged internally without being dispatched to the listener.

Advanced Usage
--------------


Take a look at the [FullScannerActivity.kt](./zbar-sample/src/main/java/me/dm7/barcodescanner/zbar/sample/fullscanner/FullScannerActivity.kt) or [FullScannerFragment.kt](./zbar-sample/src/main/java/me/dm7/barcodescanner/zbar/sample/fullscanner/FullScannerFragment.kt) classes to get an idea of advanced usage.  

Interesting methods on the ZBarScannerView include:

```kotlin
// Toggle flash:
fun setFlash(isEnabled: Boolean)

// Toggle autofocus:
fun setAutoFocus(isEnabled: Boolean)

// Specify interested barcode formats:
fun setFormats(formats: List<BarcodeFormat>?)

// Specify the cameraId to start with:
fun startCamera(cameraId: Int)
```

Specify front-facing or rear-facing cameras using `startCamera(cameraId)` with a device-specific camera identifier; obtain camera permission first. `startCamera()` prefers a back-facing camera.

`setFormats(null)` restores `BarcodeFormat.ALL_FORMATS`; `setFormats(emptyList())` **disables all ZBar barcode formats**. The default list includes `PARTIAL`, which denotes an intermediate detection state rather than a complete decoded barcode.

Supported Formats:

```kotlin
BarcodeFormat.PARTIAL
BarcodeFormat.EAN8
BarcodeFormat.UPCE
BarcodeFormat.ISBN10
BarcodeFormat.UPCA
BarcodeFormat.EAN13
BarcodeFormat.ISBN13
BarcodeFormat.I25
BarcodeFormat.DATABAR
BarcodeFormat.DATABAR_EXP
BarcodeFormat.CODABAR
BarcodeFormat.CODE39
BarcodeFormat.PDF417
BarcodeFormat.QRCODE
BarcodeFormat.CODE93
BarcodeFormat.CODE128
```

Rebuilding ZBar Libraries
=========================

> These historical instructions are preserved from the original project and have **not** been verified with current Android SDK and NDK tooling. They are **not needed** when installing the published ZBar artifact through Maven Central; native library compatibility depends on device ABI and supported page size.

```bash
mkdir some_work_dir
cd some_work_dir
wget http://ftp.gnu.org/pub/gnu/libiconv/libiconv-1.14.tar.gz
tar zxvf libiconv-1.14.tar.gz
```

Patch the localcharset.c file:
vim libiconv-1.14/libcharset/lib/localcharset.c

On line 48, add the following line of code:

```bash
# undef HAVE_LANGINFO_CODESET
```

Save the file and continue with steps below:
```bash
cd libiconv-1.14
./configure
cd ..
hg clone http://hg.code.sf.net/p/zbar/code zbar-code
cd zbar-code/android
android update project -p . -t 'android-19'
```

Open jni/Android.mk file and add fPIC flag to LOCAL_C_FLAGS.
Open jni/Application.mk file and specify APP_ABI targets as needed.

```bash
ant -Dndk.dir=$NDK_HOME  -Diconv.src=some_work_dir/libiconv-1.14 zbar-clean zbar-all
```

Upon completion you can grab the .so and .jar files from the libs folder.

Credits
=======

Almost all of the code for these library projects is based on:

1. CameraPreview app from Android SDK APIDemos
2. The ZXing project: https://github.com/zxing/zxing
3. The ZBar Android SDK: https://github.com/ZBar/ZBar/tree/master/android (Previously: http://sourceforge.net/projects/zbar/files/AndroidSDK/)

Contributors
============

https://github.com/dm77/barcodescanner/graphs/contributors

License
=======
License for code written in this project is: Apache License, Version 2.0

License for zxing and zbar projects is here:
- https://github.com/zxing/zxing/blob/master/LICENSE
- https://github.com/ZBar/ZBar/tree/master/android
