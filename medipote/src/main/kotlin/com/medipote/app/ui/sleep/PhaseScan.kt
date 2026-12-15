package com.medipote.app.ui.sleep

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Task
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
    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }

    /** Makes sure Play services has the text model (asks it to download it the first time), then reads the picture. */
    suspend fun read(context: Context, uri: Uri): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val installer = ModuleInstall.getClient(context)
            if (!installer.areModulesAvailable(recognizer).await().areModulesAvailable()) {
                installer.installModules(ModuleInstallRequest.newBuilder().addApi(recognizer).build()).await()
            }
            return recognizer.process(InputImage.fromFilePath(context, uri)).await().text
        } finally {
            recognizer.close()
        }
    }
}
