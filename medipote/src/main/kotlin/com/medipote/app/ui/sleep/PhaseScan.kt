package com.medipote.app.ui.sleep

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Reads the text of a picture on the phone. The model lives in Google Play services (the app stays small, and has no Internet
 * permission: Play services downloads the model itself, once). The picture never leaves the phone.
 */
object PhaseScan {
    suspend fun read(context: Context, uri: Uri): String = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            recognizer.process(InputImage.fromFilePath(context, uri))
                .addOnSuccessListener { cont.resume(it.text); recognizer.close() }
                .addOnFailureListener { cont.resumeWithException(it); recognizer.close() }
        } catch (e: Exception) {
            recognizer.close()
            cont.resumeWithException(e)
        }
    }
}
