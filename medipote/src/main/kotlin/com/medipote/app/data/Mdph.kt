package com.medipote.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.Serializable

/** Where the file is: from the preparation to the decision (and a possible appeal). */
@Serializable
enum class MdphStage(val label: String, val emoji: String) {
    PREPARING("Je prépare mon dossier", "📝"),
    SENT("Dossier envoyé", "📮"),
    REVIEW("La MDPH étudie mon dossier", "🔎"),
    DECIDED("Décision reçue", "📬"),
    APPEAL("Recours en cours", "⚖️"),
}

/** A thing to do for the file. [key] ties it to the suggested list (so it can be ticked by the app); a task of the person's own has none. */
@Serializable
data class MdphTask(
    val id: String,
    val text: String,
    /** « prepare », « documents », « send » or « follow ». */
    val category: String,
    val done: Boolean = false,
    @Serializable(with = LocalDateSerializer::class) val due: LocalDate? = null,
    @Serializable(with = LocalDateSerializer::class) val doneOn: LocalDate? = null,
    val key: String? = null,
)

/** A professional to see for the file: the role, who, how to reach them, when, and whether it was done. */
@Serializable
data class MdphPro(
    val id: String,
    /** An id of [com.medipote.app.domain.Mdph.ROLES]. */
    val role: String,
    val name: String = "",
    val phone: String = "",
    @Serializable(with = LocalDateTimeSerializer::class) val appointment: LocalDateTime? = null,
    /** The appointment of the agenda made for it, so it rings like the others. */
    val appointmentId: String? = null,
    val seen: Boolean = false,
    val note: String = "",
)

/** A line of the file's own diary: a call, a letter received, a paper sent. */
@Serializable
data class MdphEvent(
    val id: String,
    @Serializable(with = LocalDateSerializer::class) val date: LocalDate,
    val text: String,
)

/**
 * « Mon dossier MDPH »: what is asked for, where the file is, the tasks, the professionals to see, the dates and a small diary. All of it stays on the phone;
 * the app follows the file, it does not decide anything: the MDPH does.
 */
@Serializable
data class MdphFile(
    @Serializable(with = LocalDateSerializer::class) val started: LocalDate,
    /** Ids of [com.medipote.app.domain.Mdph.REQUESTS]. */
    val requests: List<String> = emptyList(),
    val stage: MdphStage = MdphStage.PREPARING,
    @Serializable(with = LocalDateSerializer::class) val sentOn: LocalDate? = null,
    @Serializable(with = LocalDateSerializer::class) val acknowledgedOn: LocalDate? = null,
    /** The day the decision was notified (the date of the letter or of the reception). */
    @Serializable(with = LocalDateSerializer::class) val decidedOn: LocalDate? = null,
    val tasks: List<MdphTask> = emptyList(),
    val pros: List<MdphPro> = emptyList(),
    val events: List<MdphEvent> = emptyList(),
    /** The file number given by the MDPH, and how to reach it. */
    val reference: String = "",
    val mdphName: String = "",
    val mdphPhone: String = "",
    val notes: String = "",
)
