package me.dm7.barcodescanner.zxing.sample.qrcodegenerator

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.core.view.SoftwareKeyboardControllerCompat
import androidx.core.widget.doOnTextChanged
import com.google.zxing.WriterException
import me.dm7.barcodescanner.zxing.encoder.QRCodeEncoder
import me.dm7.barcodescanner.zxing.sample.base.BaseScannerActivity
import me.dm7.barcodescanner.zxing.sample.databinding.ActivityQrCodeGeneratorBinding

private const val MAX_QR_CODE_LENGTH = 100

class QRCodeGeneratorActivity : BaseScannerActivity() {

    private var binding: ActivityQrCodeGeneratorBinding? = null
    private var qrText: String? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        binding = ActivityQrCodeGeneratorBinding.inflate(layoutInflater)
        setContentView(binding?.root)

        setupToolbar(toolbar = binding?.toolbar)

        setupView()
    }

    private fun setupView() {
        binding?.apply {
            fun updateInput(value: String) {
                val maxLength = MAX_QR_CODE_LENGTH

                qrText = value.takeIf { text ->
                    text.isNotEmpty() && text.length <= maxLength
                }

                buttonGenerateQr.isEnabled = qrText != null

                editQr.error = if (value.length > maxLength) {
                    "Maximum input length is $maxLength UTF-16 code units."
                } else {
                    null
                }
            }

            updateInput(editQr.text?.toString().orEmpty())

            editQr.doOnTextChanged { text, _, _, _ ->
                updateInput(text?.toString().orEmpty())
            }

            buttonGenerateQr.setOnClickListener {
                val value = qrText ?: return@setOnClickListener

                editQr.hideKeyboard()

                try {
                    val bitmap = QRCodeEncoder.encodeQRCode(value = value)
                    imageResult.setImageBitmap(bitmap)
                } catch (exception: IllegalArgumentException) {
                    editQr.error = exception.message ?: "Invalid QR code input."
                } catch (exception: WriterException) {
                    Log.e("QRCodeGenerator", "Failed to generate QR code.", exception)

                    Toast.makeText(
                        this@QRCodeGeneratorActivity,
                        "Unable to generate QR code.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun View.hideKeyboard() {
        SoftwareKeyboardControllerCompat(this).hide()
        clearFocus()
    }
}
