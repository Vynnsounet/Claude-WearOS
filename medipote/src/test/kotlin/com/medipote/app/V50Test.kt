package com.medipote.app

import com.medipote.app.data.AppRepository
import com.medipote.app.data.AppState
import com.medipote.app.data.MdphPro
import com.medipote.app.data.MdphStage
import com.medipote.app.data.Settings
import com.medipote.app.domain.AppSearch
import com.medipote.app.domain.Mdph
import com.medipote.app.domain.Pause
import com.medipote.app.domain.Subjects
import com.medipote.app.notifications.AlarmKind
import com.medipote.app.notifications.ReminderPlanner
import com.medipote.app.ui.HubCatalog
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.50: the follow-up of a disability file (MDPH): steps, tasks, papers, professionals, dates. */
class V50Test {
    private val today = LocalDate.of(2027, 9, 14)

    private fun started(requests: List<String> = listOf("rqth", "aah")) = Mdph.start(AppState(onboarded = true), today, requests)

    @Test
    fun startingMakesAFileWithItsSuggestedTasks() {
        val s = started()
        val f = s.mdph!!
        assertEquals(today, f.started)
        assertEquals(MdphStage.PREPARING, f.stage)
        assertEquals(listOf("rqth", "aah"), f.requests)
        assertTrue(f.tasks.any { it.key == "life_project" })
        assertTrue(f.tasks.any { it.key == "cert_done" && it.category == "documents" })
        assertTrue(f.tasks.any { it.key == "send" && it.category == "send" })
        assertTrue(f.tasks.any { it.key == "appeal" && it.category == "follow" })
        assertEquals("unique ids", f.tasks.size, f.tasks.map { it.id }.toSet().size)
        // starting twice does not start over
        assertEquals(s, Mdph.start(s, today.plusDays(3), listOf("cmi")))
    }

    @Test
    fun theTasksFollowWhatIsAskedFor() {
        val rqth = started(listOf("rqth")).mdph!!
        assertTrue(rqth.tasks.any { it.key == "work_doctor" })
        assertFalse(rqth.tasks.any { it.key == "photo" || it.key == "needs_review" })
        assertTrue(started(listOf("cmi")).mdph!!.tasks.any { it.key == "photo" })
        assertTrue(started(listOf("pch")).mdph!!.tasks.any { it.key == "needs_review" })
        // turning one on or off brings or takes its tasks, and keeps what is ticked and what is the person's own
        var f = started(listOf("rqth")).mdph!!
        f = Mdph.setTask(f, "t_work_doctor", true, today)
        f = Mdph.addTask(f, "Appeler la CAF", "follow", today.plusDays(5))
        f = Mdph.toggleRequest(f, "cmi")
        assertTrue(f.tasks.any { it.key == "photo" })
        f = Mdph.toggleRequest(f, "rqth")
        assertTrue("ticked stays", f.tasks.any { it.key == "work_doctor" && it.done })
        assertTrue("own stays", f.tasks.any { it.text == "Appeler la CAF" })
        f = Mdph.toggleRequest(f, "cmi")
        assertFalse(f.tasks.any { it.key == "photo" })
    }

    @Test
    fun tasksAreTickedAddedAndRemoved() {
        var f = started().mdph!!
        val (done0, total) = Mdph.progress(f)
        assertEquals(0, done0)
        f = Mdph.setTask(f, "t_form_get", true, today)
        assertEquals(1 to total, Mdph.progress(f))
        assertEquals(today, f.tasks.first { it.id == "t_form_get" }.doneOn)
        f = Mdph.setTask(f, "t_form_get", false, today)
        assertNull(f.tasks.first { it.id == "t_form_get" }.doneOn)
        // own task: trimmed, kept, removed
        f = Mdph.addTask(f, "  Demander un rendez-vous à la MDPH  ", "send", null)
        val mine = f.tasks.last()
        assertEquals("Demander un rendez-vous à la MDPH", mine.text)
        assertNull(mine.key)
        assertEquals(f, Mdph.addTask(f, "   ", "send", null))
        assertFalse(Mdph.removeTask(f, mine.id).tasks.any { it.id == mine.id })
    }

    @Test
    fun theNextThingsComeWithTheirDatesFirst() {
        var f = started().mdph!!
        f = Mdph.setDue(f, "t_reports", today.plusDays(9))
        f = Mdph.setDue(f, "t_cert_book", today.plusDays(2))
        assertEquals(listOf("t_cert_book", "t_reports", "t_form_get"), Mdph.next(f, 3).map { it.id })
        // done ones leave the list
        f = Mdph.setTask(f, "t_cert_book", true, today)
        assertEquals("t_reports", Mdph.next(f, 1).single().id)
    }

    @Test
    fun theStagesCarryTheirDatesAndTickWhatTheySay() {
        var f = started().mdph!!
        f = Mdph.setStage(f, MdphStage.SENT, today, today)
        assertEquals(MdphStage.SENT, f.stage)
        assertEquals(today, f.sentOn)
        assertTrue(f.tasks.first { it.key == "send" }.done)
        assertTrue(f.tasks.first { it.key == "note_sent" }.done)
        assertFalse("not what was not said", f.tasks.first { it.key == "reply" }.done)
        f = Mdph.setStage(f, MdphStage.REVIEW, today.plusDays(10), today.plusDays(10))
        assertEquals(today.plusDays(10), f.acknowledgedOn)
        assertTrue(f.tasks.first { it.key == "ack" }.done)
        f = Mdph.setStage(f, MdphStage.DECIDED, today.plusDays(90), today.plusDays(90))
        assertEquals(today.plusDays(90), f.decidedOn)
        assertTrue(f.tasks.first { it.key == "decision" }.done)
    }

    @Test
    fun theDelaysAreSaidAsUsualOnes_andToCheck() {
        var f = started().mdph!!
        assertTrue(Mdph.dateNotes(f, today).isEmpty())
        f = Mdph.setStage(f, MdphStage.SENT, today, today)
        assertEquals(today.plusMonths(4), Mdph.expectedAnswer(f))
        val waiting = Mdph.dateNotes(f, today.plusDays(30)).single()
        assertTrue(waiting.contains("en principe") && waiting.contains("changent selon les départements"))
        val late = Mdph.dateNotes(f, today.plusMonths(5)).single()
        assertTrue(late.contains("sont passés") && late.contains("appeler"))
        val d = today.plusMonths(4)
        f = Mdph.setStage(f, MdphStage.DECIDED, d, d)
        assertEquals(d.plusMonths(2), Mdph.appealUntil(f))
        val appeal = Mdph.dateNotes(f, d.plusDays(10)).single()
        assertTrue(appeal.contains("en principe") && appeal.contains("2 mois") && appeal.contains("Vérifie"))
        // nothing to say once it is over
        assertTrue(Mdph.dateNotes(f.copy(stage = MdphStage.APPEAL), d.plusDays(10)).isEmpty())
    }

    @Test
    fun theProfessionalsAreListedAndMakeAnAppointment() {
        var f = started().mdph!!
        assertTrue(Mdph.suggestedRoles(f).any { it.id == "gp" })
        val pro = MdphPro("p1", "gp", name = "  Dr Martin ", phone = " 01 02 03 04 05 ", appointment = LocalDateTime.of(2027, 9, 20, 10, 30), appointmentId = "mdph_p1", note = "demander le certificat")
        f = Mdph.savePro(f, pro)
        val saved = f.pros.single()
        assertEquals("Dr Martin", saved.name)
        assertEquals("01 02 03 04 05", saved.phone)
        assertFalse(Mdph.suggestedRoles(f).any { it.id == "gp" })
        val ap = Mdph.appointmentFor(saved)!!
        assertEquals("mdph_p1", ap.id)
        assertEquals("Dossier MDPH : Médecin traitant", ap.title)
        assertEquals("Dr Martin", ap.doctor)
        assertEquals(LocalDateTime.of(2027, 9, 20, 10, 30), ap.dateTime)
        assertNull("no date, no appointment", Mdph.appointmentFor(saved.copy(appointment = null)))
        // editing keeps one line; seen can be ticked
        f = Mdph.savePro(f, saved.copy(seen = true))
        assertEquals(1, f.pros.size)
        assertTrue(f.pros.single().seen)
        assertTrue(Mdph.removePro(f, "p1").pros.isEmpty())
        Mdph.ROLES.forEach { assertNotNull(it.id, Mdph.roleOf(it.id)) }
    }

    @Test
    fun theDiaryKeepsTheLatestFirst() {
        var f = started().mdph!!
        f = Mdph.addEvent(f, today, "J'ai appelé la MDPH")
        f = Mdph.addEvent(f, today.plusDays(3), "  Courrier reçu  ")
        assertEquals(listOf("Courrier reçu", "J'ai appelé la MDPH"), f.events.map { it.text })
        assertEquals(f, Mdph.addEvent(f, today, "   "))
        assertEquals(1, Mdph.removeEvent(f, f.events.first().id).events.size)
    }

    @Test
    fun theCardSaysWhereItIs() {
        assertEquals("Suivre mon dossier : étapes, tâches, professionnels", Mdph.preview(AppState()))
        val s = started()
        assertTrue(Mdph.preview(s).startsWith("Je prépare mon dossier · 0/"))
    }

    @Test
    fun aTaskWithADateRingsThatMorning_notOnceDone_notTooFarAhead() {
        var f = started().mdph!!
        f = Mdph.setDue(f, "t_reports", today.plusDays(1))
        f = Mdph.setDue(f, "t_cert_book", today.plusDays(20))
        val s = AppState(onboarded = true, mdph = f, settings = Settings(notificationsEnabled = true))
        val now = today.atTime(10, 0)
        val alarms = ReminderPlanner.plan(s, now).filter { it.kind == AlarmKind.MDPH }
        assertEquals(1, alarms.size)
        assertEquals(today.plusDays(1).atTime(9, 0), alarms.single().time)
        assertEquals("t_reports", alarms.single().ref)
        val done = s.copy(mdph = Mdph.setTask(f, "t_reports", true, today))
        assertTrue(ReminderPlanner.plan(done, now).none { it.kind == AlarmKind.MDPH })
        assertTrue("a pause silences it", Pause.silences(com.medipote.app.data.ReminderPause(), AlarmKind.MDPH))
    }

    @Test
    fun oldSavesLoad_andTheFileRoundTrips() {
        val old = AppRepository.JSON.decodeFromString(AppState.serializer(), """{"onboarded":true}""")
        assertNull(old.mdph)
        var s = started()
        s = s.copy(mdph = Mdph.savePro(Mdph.addEvent(s.mdph!!, today, "Départ"), MdphPro("p1", "social", name = "A. Dupont")))
        assertEquals(s, AppRepository.JSON.decodeFromString(AppState.serializer(), AppRepository.JSON.encodeToString(AppState.serializer(), s)))
    }

    @Test
    fun itIsACardOfSoins_withItsSections_andFoundBySearch() {
        assertTrue(HubCatalog.EVERYTHING.any { it.key == "soins:mdph" })
        assertTrue(HubCatalog.cards(AppState()).first { it.first == "Soins" }.second.any { it.key == "soins:mdph" })
        assertEquals("treatments?card=soins:mdph&section=mdph:tasks", Subjects.resolve("mdph:tasks").route)
        assertEquals("treatments?card=soins:mdph", Subjects.resolve("soins:mdph").route)
        assertTrue(AppSearch.query(AppState(), "mdph").any { it.id == "soins:mdph" })
        assertTrue(AppSearch.query(AppState(), "handicap").any { it.id == "soins:mdph" })
        assertTrue(AppSearch.query(AppState(), "rqth").any { it.id == "soins:mdph" })
    }

    @Test
    fun theWordsAreCarefulAboutWhoDecides() {
        assertTrue(Mdph.DISCLAIMER.contains("C'est la MDPH qui décide"))
        assertTrue(Mdph.DISCLAIMER.contains("ne garantit aucune décision"))
        // nothing in the tasks promises a result or gives a rate
        Mdph.defaultTasks(Mdph.REQUESTS.map { it.id }).forEach { assertFalse(it.text, it.text.contains("taux", ignoreCase = true) || it.text.contains("garanti", ignoreCase = true)) }
    }
}
