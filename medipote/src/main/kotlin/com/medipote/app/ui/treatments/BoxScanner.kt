package com.medipote.app.ui.treatments

import android.content.Context
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Reads the code of a medicine box with Google's code scanner, which runs in Google Play services:
 * the app asks for no camera permission and no Internet access, and nothing is sent anywhere.
 * The scanner module is fetched by Play services the first time (it needs a connection once); if that fails, the reason is told.
 */
object BoxScanner {
    /** What to tell about a failure: the cause in plain words, then the way out. */
    fun explain(e: Throwable?): String {
        val text = e?.message.orEmpty()
        val why = when {
            e is com.google.android.gms.common.api.ApiException && e.statusCode == 7 -> "Le téléphone n'a pas pu télécharger le lecteur de codes de Google (connexion ?). Connecte-toi à Internet une fois, puis réessaie."
            text.contains("Waiting for the Google code scanner", true) || text.contains("module", true) || text.contains("download", true) ->
                "Le lecteur de codes de Google n'est pas encore installé sur le téléphone. Connecte-toi à Internet une fois, puis réessaie."
            text.contains("camera", true) -> "L'appareil photo n'a pas pu s'ouvrir (est-il utilisé par une autre appli ?)."
            e == null -> "Le lecteur de codes n'a pas pu s'ouvrir."
            else -> "Le lecteur de codes n'a pas pu s'ouvrir (${text.ifBlank { e.javaClass.simpleName }.take(120)})."
        }
        return "$why Tu peux aussi chercher le médicament par son nom."
    }

    fun scan(context: Context, onCode: (String) -> Unit, onFail: (Throwable?) -> Unit, onCancel: () -> Unit = {}) {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_DATA_MATRIX, Barcode.FORMAT_EAN_13, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()
        runCatching {
            val scanner = GmsBarcodeScanning.getClient(context, options)
            val start = {
                scanner.startScan()
                    .addOnSuccessListener { code -> onCode(code.rawValue ?: code.displayValue.orEmpty()) }
                    .addOnCanceledListener { onCancel() }
                    .addOnFailureListener { onFail(it) }
            }
            // Ask Play services to have the scanner module first: without it the scan fails silently on some phones.
            val installer = ModuleInstall.getClient(context)
            installer.areModulesAvailable(scanner)
                .addOnSuccessListener { available ->
                    if (available.areModulesAvailable()) start()
                    else installer.installModules(ModuleInstallRequest.newBuilder().addApi(scanner).build())
                        .addOnSuccessListener { start() }
                        .addOnFailureListener { onFail(it) }
                }
                .addOnFailureListener { start() }
        }.onFailure { onFail(it) }
    }
}
