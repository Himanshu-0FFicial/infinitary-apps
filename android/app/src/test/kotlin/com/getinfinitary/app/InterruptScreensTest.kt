package com.getinfinitary.app

import android.app.Application
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.getinfinitary.kit.PhoneRequest
import com.getinfinitary.kit.StandInComputer
import com.getinfinitary.kit.get
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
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
class InterruptScreensTest : PhoneScreenFixture() {
    private fun turn(reply: JsonElement): JsonElement = JsonObject(conversation["lastTurn"]!!.jsonObject + ("reply" to reply))

    private fun working(dark: Boolean) {
        val computer = StandInComputer(mapOf(PhoneRequest.`lastTurn`.raw to turn(JsonNull)))
        inReach(computer, dark = dark, cards = JsonArray(emptyList()))
        computer.frame("t" to "push", "seq" to 1, "channel" to "inf:event", "payload" to mapOf("type" to "firstmate_state", "busy" to true))
        until { showing("last-turn") }
        until { compose.waitForIdle(); showing("last-turn-reply") }
        val look = if (dark) "dark" else "light"
        picture("interrupt-offered-$look")
        picture("interrupt-quiet-$look")
        compose.onNodeWithTag("message-input").performTextInput("Check the tide table")
        compose.waitForIdle()
        picture("interrupt-stopping-$look")
    }

    @Test fun light() = working(false)
    @Test fun dark() = working(true)

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun small() {
        val computer = StandInComputer(mapOf(PhoneRequest.`lastTurn`.raw to turn(JsonNull)))
        inReach(computer, cards = JsonArray(emptyList()))
        computer.frame("t" to "push", "seq" to 1, "channel" to "inf:event", "payload" to mapOf("type" to "firstmate_state", "busy" to true))
        until { showing("last-turn-reply") }
        picture("interrupt-small-phone")
    }

    private fun interrupted(dark: Boolean) {
        val computer = StandInComputer(mapOf(PhoneRequest.`lastTurn`.raw to StandInComputer.json(mapOf(
            "you" to "chart the open tasks", "askId" to "ask-hung", "sentAt" to 1_795_366_000_000, "previous" to null,
            "reply" to mapOf("text" to "Interrupted", "interrupted" to true),
        )), PhoneRequest.`conversation`.raw to StandInComputer.json(mapOf("more" to false, "rounds" to listOf(mapOf(
            "id" to "ask-hung", "at" to 1_795_366_000_000, "kind" to "message", "you" to "chart the open tasks",
            "reply" to mapOf("text" to "Interrupted", "interrupted" to true)))))))
        inReach(computer, dark = dark, cards = JsonArray(emptyList()))
        until { computer.answer(JsonArray(emptyList())); showing("last-turn-reply") }
        val look = if (dark) "dark" else "light"
        picture("interrupted-$look")
        compose.onNodeWithTag("last-turn-reply", useUnmergedTree = true).performClick()
        until { computer.answer(JsonArray(emptyList())); showing("conversation-sheet") && showing("conversation-words") }
        picture("interrupted-conversation-$look")
    }

    @Test fun interruptedLight() = interrupted(false)
    @Test fun interruptedDark() = interrupted(true)
}
