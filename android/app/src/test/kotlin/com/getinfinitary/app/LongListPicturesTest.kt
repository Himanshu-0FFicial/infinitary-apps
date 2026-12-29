package com.getinfinitary.app

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.getinfinitary.kit.PhoneCardLinks
import com.getinfinitary.kit.PhoneRecord
import com.getinfinitary.kit.PhoneSession
import com.getinfinitary.kit.PhoneTask
import com.getinfinitary.kit.StandInComputer
import com.getinfinitary.kit.get
import com.getinfinitary.kit.list
import com.getinfinitary.kit.numeric
import com.getinfinitary.kit.text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LongListPicturesTest : PhoneScreenFixture() {
    private val titles = listOf("Sound the north channel", "Mark the sandbank", "Move the red buoy", "Check the tide gauge",
        "Repaint the pier lights", "Survey the slipway", "Order new mooring lines", "Print the harbour map", "Update the storm notice")

    private fun task(waits: Boolean): PhoneTask {
        val recorded = StandInComputer.recorded("PhoneTaskRecord.generated.json")
        val row = recorded["cases"].list.single { it["name"].text == "queued, waiting on two tasks" }["row"]!!.jsonObject
        val keys = (3010..3044).joinToString(",") { "\"INF-$it\"" }
        val waiting = titles.mapIndexed { index, title -> """{"key":"INF-${3050 + index}","title":"$title"}""" }.joinToString(",")
        val more = Json.parseToJsonElement("""{"blockedBy":[${if (waits) keys else ""}],"dropEffects":{"parts":[],"underway":[],"waiting":[$waiting]}}""").jsonObject
        return PhoneTask.read(JsonObject(row + more))
    }

    private fun record(task: PhoneTask, dropping: Boolean) {
        val now = StandInComputer.recorded("PhoneTaskRecord.generated.json")["now"].numeric!!
        val session = PhoneSession(mac, { StandInComputer() }, scope, "1.0.0")
        compose.setContent {
            PhoneLook(dark = false) {
                Column(Modifier.fillMaxSize().background(LocalPalette.current.background).padding(PhoneTheme.space4),
                    verticalArrangement = Arrangement.spacedBy(PhoneTheme.space4)) {
                    Head(task, now)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(PhoneTheme.space3)) {
                        InfoContent(session, task, now) {}
                    }
                    RecordBar(task, checkNotNull(PhoneRecord.bar(task)), dropping, null, true, {}, {}, {}, {}, {})
                }
            }
        }
    }

    private fun both(name: String, toggle: String) {
        picture("long-$name")
        if (!showing(toggle)) return
        compose.onNodeWithTag(toggle, useUnmergedTree = true).performClick()
        picture("long-$name-open")
    }

    @Test fun waitingOn() { record(task(waits = true), dropping = false); both("waiting-on", "task-record-attention-more") }

    @Test fun dropQuestion() {
        record(task(waits = false), dropping = true)
        both("drop-question", (0..3).map { "drop-question-more-$it" }.firstOrNull { showing(it) } ?: "none")
    }

    @Test fun shareFiles() {
        val files = listOf("harbour-map.pdf", "tide-table.csv", "crew-rota.txt", "north-channel.png", "sandbank.png", "pier-lights.pdf",
            "slipway-survey.pdf", "mooring-lines.csv", "storm-notice.txt", "gauge-readings.csv", "buoy-positions.csv")
        val preview = PhoneCardLinks.Preview(
            cardId = "phone-share-card", digest = "sha256-preview", title = "The harbour survey", html = "<p>The survey is done.</p>", scripts = false,
            details = emptyList(), pictures = emptyList(), files = files, recordings = false,
            choices = PhoneCardLinks.Choices(show = emptyList(), hide = emptyList(), leaveOut = emptyList(), name = "Sam", days = 7),
            allowance = PhoneCardLinks.Allowance(0, 3, 7, null), link = null,
        )
        val actions = ShareSheetActions(change = {}, name = {}, nameDone = {}, hideSelection = {}, showDecision = {}, switchPosts = {},
            create = {}, update = {}, end = {}, copy = {}, close = {})
        compose.setContent {
            PhoneLook(dark = false) {
                Column(Modifier.fillMaxSize().background(LocalPalette.current.panel)) {
                    ShareSheetBody(ShareSheetState(preview, preview.choices, link = null, refusal = null), word = "", onWord = {}, actions = actions) {
                        Text("The survey is done.", style = PhoneFonts.body, color = LocalPalette.current.text)
                    }
                }
            }
        }
        compose.onNodeWithTag("share-stays").performScrollTo()
        picture("long-share")
        if (!showing("share-files")) return
        compose.onNodeWithTag("share-files").performClick()
        compose.onNodeWithTag("share-files-rows").performScrollTo()
        picture("long-share-open")
    }
}
