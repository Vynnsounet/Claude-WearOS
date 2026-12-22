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

    /**
     * The text as the eye reads it: what sits at the same height is one row (« Sommeil léger 76 % +16 % 7h17min »), left to right.
     * The reader gives a column of names then a column of values; reading by rows puts each name back next to its value.
     */
    internal fun rows(text: com.google.mlkit.vision.text.Text): String {
        class Piece(val text: String, val left: Int, val centre: Int, val height: Int)
        val pieces = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
            line.boundingBox?.let { Piece(line.text, it.left, it.centerY(), it.height().coerceAtLeast(1)) }
        }.sortedBy { it.centre }
        if (pieces.isEmpty()) return text.text
        val rows = ArrayList<MutableList<Piece>>()
        for (p in pieces) {
            val row = rows.lastOrNull()
            if (row != null && kotlin.math.abs(row.map { it.centre }.average() - p.centre) <= 0.6 * minOf(p.height, row.minOf { it.height })) row += p
            else rows += mutableListOf(p)
        }
        return rows.joinToString("\n") { row -> row.sortedBy { it.left }.joinToString(" ") { it.text } }
    }

    /** Makes sure Play services has the text model (asks it to download it the first time), then reads the picture. */
    suspend fun read(context: Context, uri: Uri): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val installer = ModuleInstall.getClient(context)
            if (!installer.areModulesAvailable(recognizer).await().areModulesAvailable()) {
                installer.installModules(ModuleInstallRequest.newBuilder().addApi(recognizer).build()).await()
            }
            return rows(recognizer.process(InputImage.fromFilePath(context, uri)).await())
        } finally {
            recognizer.close()
        }
    }
}
