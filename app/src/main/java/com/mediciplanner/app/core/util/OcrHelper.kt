package com.mediciplanner.app.core.util

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

open class OcrHelper(private val context: Context) {

    open fun recognizeText(
        imageUri: Uri,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        try {
            val image = InputImage.fromFilePath(context, imageUri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    Log.d(
                        TAG,
                        "Raw ML Kit OCR text (${visionText.textBlocks.size} blocks):\n${visionText.text}"
                    )
                    visionText.textBlocks.forEachIndexed { blockIndex, block ->
                        block.lines.forEachIndexed { lineIndex, line ->
                            Log.d(TAG, "OCR[block=$blockIndex, line=$lineIndex]: ${line.text}")
                        }
                    }
                    onSuccess(visionText.text)
                }
                .addOnFailureListener { exception ->
                    Log.e(TAG, "ML Kit OCR recognition failed", exception)
                    onFailure(exception)
                }
                .addOnCompleteListener {
                    recognizer.close()
                }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare InputImage for OCR", e)
            onFailure(e)
        }
    }

    private companion object {
        const val TAG = "MediciOCR"
    }
}
