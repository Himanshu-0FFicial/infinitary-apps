package com.getinfinitary.app.journeys

import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.core.view.children
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.getinfinitary.kit.PhoneMessages
import java.io.ByteArrayOutputStream
import java.time.LocalTime
import java.util.regex.Pattern
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The `cards-capture` part (scripts/android-test-plan.ts), what the iPhone's `testCardCapture` checks. The captain's ask
 * (INF-17658): "is the card body content able to make use of camera and microphone? (i want them to be able to do so" and
 * "similar to how a browser exposes those to a normal website, following web standard".
 *
 * Data: the disposable home's capture cards, whose code is standard web code that a website and the desktop's card
 * run unchanged (tests/helpers/phoneCapture.ts), over the emulator's own drawn camera and its microphone, which hears
 * nothing. A real camera or microphone and the device's lock are left to a person with a device.
 * Completion: nothing opens before Allow and Android's own question; the card draws the pictures and records the sound;
 * a chip with its own Stop shows while the row is scrolled out of sight; the row's menu changes the camera and the
 * capture goes on; Stop, a ringing phone, the page behind the app, another tab, a sheet and a revised card each end it,
 * and nothing but a press starts it again; a call takes the microphone and leaves the camera; what a card heard leaves
 * only from a press, and words typed on the on-screen keyboard or pasted are one; a card's own Play plays; and a card that
 * asks as it loads, beside the shown one or in front, draws its row.
 */
@RunWith(AndroidJUnit4::class)
class CardsCaptureJourney : CardBodyJourney() {
    // One test: the join link works once, so every step reads the one home the first step joined.
    private val lines = mutableListOf<String>()

    // The live walk, on this temporary branch alone.
    @Test fun liveWalk() {
        try {
            step("The project's own capture journey, each look as it checks the row")
            cardUsesTheCameraAndMicrophone()
            showCard(GAME)
            endings()
            assertTrue("A call did not stand while a card captured: $missed", missed.isEmpty())
        } finally {
            keep("transcript.txt", lines.joinToString("\n").toByteArray())
        }
    }

    private fun walk() {
        launchFresh()
        join()

        step("A card that asks as it loads is the first card shown: the app is opened on it, and nobody presses")
        val first = home("lab-first").getString("title")
        cardTitle(first)
        relaunch()
        cardTitle(first)
        asks()
        CardNodes.staysTrue(6_000, "The row left, or something opened, with no press") { exists(ALLOW) && !exists(STOP) }
        says("early: waiting")
        look("six seconds later")
        shot("first-asks")

        step("Not now")
        tap(NOT_NOW)
        says("early: NotAllowedError")
        assertTrue("The row stayed after Not now\n${dump()}", waitForGone(ALLOW))
        look()
        shot("first-not-now")

        step("Open the app on the card again: it asks again. Press Allow, and Android asks once")
        relaunch()
        cardTitle(first)
        asks()
        look()
        tap(ALLOW)
        requireVisible(By.res(SYSTEM_ALLOW), "Android's question", 20_000)
        shot("first-android-asks")
        requireVisible(By.res(SYSTEM_ALLOW), "Android's question", 20_000).tapWhenStill()
        lines += "  Android asked, and its Allow was pressed"
        says("early: opened")
        requireVisible(STOP, "Stop", 20_000)
        look()
        shot("first-on")
        tap(STOP)
        over(told = false)
        look("after Stop")

        step("Another card that asks as it loads, loaded beside the shown one")
        val two = home("lab-beside")
        val (game, beside) = listOf("game", "beside").map(two::getString)
        eventually("The row never held three cards", 20_000) { device.findObject(By.res("card-pager-count"))?.text?.endsWith("3") }
        showCard(game)
        says("ready: yes")
        eventually("The bodies beside never loaded", 30_000) { pages().count { it.second } >= 2 }
        CardNodes.staysTrue(4_000, "A card out of sight drew its row") { !exists(ALLOW) }
        lines += "  card pages loaded: ${pages().map { it.first }}"
        look("the bodies beside have loaded")
        shot("beside-out-of-sight")

        step("Swipe to it: its row comes with it")
        var arrived = false
        for (left in listOf(true, false)) {
            swipe(left)
            CardNodes.waitUntil(10_000) { runCatching { device.findObjects(By.res("card-title")).singleOrNull()?.text }.getOrNull().let { it != null && it != game } }
            val shown = card()?.text
            lines += "  swiped ${if (left) "left" else "right"}: $shown"
            if (shown == beside) { arrived = true; break }
            showCard(game)
        }
        assertTrue("No swipe brought $beside\n${dump()}", arrived)
        asks()
        says("early: waiting")
        look()
        shot("beside-swiped-to")
        CardNodes.staysTrue(6_000, "The row left, or something opened, with no press") { exists(ALLOW) && !exists(STOP) }
        says("early: waiting")
        look("six seconds later, no press")
        tap(ALLOW)
        says("early: opened")
        look("after Allow")
        shot("beside-on")
        tap(STOP)
        over(told = false)

        step("The unchanged standard web file: ask, Not now, ask again without opening it again")
        showCard(game)
        says("ready: yes")
        start()
        look()
        tap(NOT_NOW)
        says("start: NotAllowedError")
        press("Start camera and microphone")
        CardNodes.staysTrue(2_000, "Not now stands until the card is opened again") { !exists(ALLOW) }
        look("asked again")

        step("Open it again and press Allow")
        showCard(first)
        showCard(game)
        start()
        tap(ALLOW)
        requireVisible(By.res(SYSTEM_ALLOW), "Android's question for the camera", 20_000).tapWhenStill()
        lines += "  Android asked for the camera, and its Allow was pressed"
        on(PhoneMessages.`captureOnBoth`())
        for (fact in listOf("start: audio live, video live", "camera permission: granted", "canvas: drawn", "impossible: OverconstrainedError", "recorder: recorded", "checks: done")) says(fact)
        CardNodes.toTop(device)
        look()
        shot("same-file-on")
        tap(STOP)
        over()
        look("after Stop")

        step("The app's own page asks, past the card's frame and the bridge, with nothing allowed")
        pageAsks()
        look()

        step("A card whose code forges messages, a press and a blank frame, and asks five times as it loads")
        val escape = home("lab-escape").getString("title")
        showCard(escape)
        asks()
        says("five asks: waiting")
        assertFalse("Something opened\n${dump()}", bodyTexts().any { "OPENED" in it })
        look()
        shot("escape-asks")
        tap(NOT_NOW)
        says(REFUSED_FIVE)
        look("after Not now")

        step("Open it again, press its button and Allow: the blank frame is still refused while the card captures")
        showCard(game)
        showCard(escape)
        press("Open the camera")
        requireVisible(By.res("capture-words").text(PhoneMessages.`captureAsksBoth`()), "the row that asks for both")
        asks()
        tap(ALLOW)
        on(PhoneMessages.`captureOnBoth`())
        says("camera: audio live, video live")
        says("blank frame while on:")
        // The five asks that waited beside the button's are answered by the same Allow, as the row says.
        assertFalse("The blank frame opened\n${dump()}", bodyTexts().any { Regex("blank frame[^\n]*OPENED").containsMatchIn(it) })
        says("send right after Allow: refused")
        says("fetch: refused")
        look()
        step("Its made-up link, tried on a person's press")
        press("Open a made-up link")
        says("made-up link: tried on a press")
        CardNodes.staysTrue(3_000, "A made-up address opened") { device.currentPackageName == instrumentation.targetContext.packageName }
        CardNodes.toTop(device)
        look()
        tap(STOP)
        over(told = false)

        step("The same card as a past card")
        home("lab-close")
        assertTrue("The closed card stayed\n${dump()}", waitForGone(By.res("card-title").text(escape), 20_000))
        home("lab-past")
        requireVisible(By.res("card-kind").text("Past"), "the past card's mark", 20_000)
        says(REFUSED_FIVE)
        requireAbsent(ALLOW, "A past card drew the row")
        look()
        shot("past")

        step("A panel that asks as it draws")
        home("panel-seed")
        requireVisible(By.res(tabRes("panels")), "the Panels tab", 20_000)
        tab("panels")
        val answer = eventually("The panel never said what it heard", 60_000) {
            device.findObjects(By.text(Pattern.compile("camera: (?!asking).*"))).firstOrNull()?.text
        }
        lines += "  panel says: $answer"
        assertFalse("The panel opened the camera", "OPENED" in answer)
        requireAbsent(ALLOW, "A panel drew the row")
        look()
        shot("panel")
        step("The walk ended")
    }

    private fun step(words: String) { lines += "\n## ${LocalTime.now().withNano(0)} $words" }

    /** The row as it stands and what the shown card's code drew. */
    private fun look(at: String = "") {
        if (at.isNotEmpty()) lines += "  -- $at"
        val row = runCatching { device.findObjects(By.res(Pattern.compile("capture-.*"))).map { "${it.resourceName} | ${it.text ?: it.contentDescription ?: ""}" } }.getOrDefault(emptyList())
        lines += "  card: ${runCatching { device.findObject(By.res("card-title"))?.text }.getOrNull()}"
        lines += "  row: ${row.ifEmpty { listOf("nothing shown") }.joinToString("; ")}"
        for (words in bodyTexts().filter { ": " in it }) for (line in words.lines()) lines += "  card says: $line"
    }

    private fun asks() {
        requireVisible(ALLOW, "the row that asks", 30_000)
        requireAbsent(STOP, "Something is on before Allow")
    }

    private fun shot(name: String) {
        val bytes = ByteArrayOutputStream()
        instrumentation.uiAutomation.takeScreenshot()?.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        keep("$name.png", bytes.toByteArray())
    }

    private fun keep(name: String, bytes: ByteArray) {
        home("lab-keep", body = JSONObject().put("name", name).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)).toString())
    }

    private fun relaunch() {
        instrumentation.runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            listOf(Stage.RESUMED, Stage.PAUSED, Stage.STARTED).flatMap { monitor.getActivitiesInStage(it) }.forEach { it.finishAndRemoveTask() }
        }
        waitForStop()
        launch()
        reach()
    }

    private fun swipe(left: Boolean) {
        val title = requireVisible(By.res("card-title"), "the shown card's title").visibleBounds
        val row = requireVisible(By.res("card-row"), "the row of cards").visibleBounds
        val far = row.left + row.width() * 9 / 10
        val near = row.left + row.width() * 3 / 10
        device.swipe(if (left) far else near, title.centerY(), if (left) near else far, title.centerY(), 20)
        CardNodes.awaitSettled()
    }

    private fun webViews(view: View): List<WebView> =
        if (view is WebView) listOf(view) else (view as? ViewGroup)?.children?.flatMap { webViews(it) }?.toList().orEmpty()

    private fun <T> onPages(read: (List<WebView>) -> T): T {
        var answer: T? = null
        instrumentation.runOnMainSync {
            val window = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.window
            answer = read(window?.let { webViews(it.decorView) }.orEmpty())
        }
        return answer!!
    }

    private fun pages(): List<Pair<String, Boolean>> = onPages { all -> all.map { "${it.url} ${it.progress}%" to (it.progress == 100) } }

    private fun pageAsks() {
        val asked = onPages { all ->
            for (page in all) page.evaluateJavascript(
                "window.__lab='waiting';(async()=>{try{const s=await navigator.mediaDevices.getUserMedia({video:true,audio:true});window.__lab='OPENED '+s.getTracks().length}catch(e){window.__lab=(e&&e.name)||String(e)}})()", null)
            all.size
        }
        assertTrue("No page to ask from", asked > 0)
        val answers = mutableListOf<String>()
        CardNodes.waitUntil(15_000) {
            val now = java.util.Collections.synchronizedList(mutableListOf<String>())
            onPages { all -> for (page in all) page.evaluateJavascript("String(window.__lab)") { now += it } }
            Thread.sleep(500)
            answers.clear()
            answers += now.toList()
            answers.size == asked && answers.none { "waiting" in it }
        }
        for (one in answers) lines += "  page itself asks: $one"
        assertTrue("The app's page gave no refusal: $answers", answers.size == asked && answers.all { "NotAllowedError" in it })
    }

    fun cardUsesTheCameraAndMicrophone() {
        launchFresh()
        join()
        val cards = home("capture-cards")
        val (game, sender, player) = listOf("game", "sender", "player").map(cards::getString)
        showCard(game)
        says("ready: yes")

        // Refused, the card hears a website's own error; Allow opens nothing until Android has its answer too.
        start()
        picture("capture-asks")
        tap(NOT_NOW)
        says("start: NotAllowedError")
        assertTrue("The row stayed after Not now\n${dump()}", waitForGone(ALLOW))
        // Not now stands until the card is opened again.
        showCard(player)
        showCard(game)
        start()
        tap(ALLOW)
        repeat(2) { requireVisible(By.res(SYSTEM_ALLOW), "Android's question for each device", 20_000).tapWhenStill() }
        on(PhoneMessages.`captureOnBoth`())
        for (fact in listOf("start: audio live, video live", "camera permission: granted", "canvas: drawn", "sound starts: running", "recorder: recorded", "checks: done"))
            says(fact)
        CardNodes.toTop(device)
        picture("capture-on")

        // Out of sight the row's place is taken by the chip.
        val (across, tall) = device.displayWidth / 2 to device.displayHeight
        device.swipe(across, tall * 3 / 4, across, tall / 4, 30)
        requireVisible(By.res("capture-chip"), "the chip while the row is out of sight")
        requireVisible(By.res("capture-chip-stop"), "the chip's own Stop")
        picture("capture-chip")
        CardNodes.toTop(device)
        assertTrue("The chip stayed beside the row\n${dump()}", waitForGone(By.res("capture-chip")))

        // The row's menu stands over the card and ends nothing, and another camera takes the first one's place.
        tap(By.res("capture-pick-camera"))
        tap(By.res("capture-pick-camera-1"))
        assertTrue("The menu stayed open\n${dump()}", waitForGone(By.res("capture-pick-camera-1")))
        CardNodes.staysTrue(LOOKED_AGAIN_MS, "The row's menu ended the capture") { exists(STOP) }
        on(PhoneMessages.`captureOnBoth`())
        requireVisible(STOP, "Stop, still on after another camera")
        tap(STOP)
        over()

        // Allowed once by Android, the card still asks each time; another tab, a sheet, a ringing phone, the app left and a
        // revision each end it.
        again()
        tab("tasks")
        tab("home")
        over()
        again()
        chromeBack()
        tap(By.res("settings-button"))
        requireVisible(By.res("settings-sheet"), "Settings over the card")
        back()
        assertTrue("Settings stayed open\n${dump()}", waitForGone(By.res("settings-sheet")))
        over()
        again()
        ring(true)
        over()
        ring(false)
        again()
        device.pressHome()
        waitForStop()
        bringBack()
        over()
        again()
        home("capture-revise-card")
        says("Second round.")
        over(told = false)

        // A call has the microphone while it lasts, and only a press gives it back.
        again()
        home("call-voice-picked")
        chromeBack()
        tap(By.res("call-start"))
        on(PhoneMessages.`captureCallBoth`())
        picture("capture-call")
        tap(By.res("call-end"))
        on(PhoneMessages.`captureFreeBoth`())
        tap(By.res("capture-microphone"))
        on(PhoneMessages.`captureOnBoth`())
        tap(STOP)

        // The card's own code sends nothing it heard; a press on its button does.
        showCard(sender)
        press("Start listening")
        tap(ALLOW)
        says("alone refused"); look()
        assertEquals("What the card heard left with no press", 0, calls())
        typeOnTheKeyboard()
        CardNodes.toTop(device)
        tap(STOP)

        showCard(player)
        says("sound before a press: held"); look()
        says("sound in a frame it makes: held")
        press("Play the clip")
        says("sound: running")
        says("video: playing"); look()

        // A card that asks as it loads, next to the newest card: it draws its row as it comes to the front, and again once
        // revised there.
        showCard(sender)
        val early = home("capture-early-card").getString("title")
        showCard(early)
        requireVisible(ALLOW, "the row of a card that asked beside the shown one", 15_000)
        tap(NOT_NOW)
        says("early: NotAllowedError")
        // Not now stands for a revision too, until the card is opened again.
        showCard(player)
        showCard(early)
        home("capture-early-card")
        says("early: waiting")
        tap(ALLOW)
        says("early: opened")
        tap(STOP)

        showCard(sender)
        press("Send what it heard")
        assertTrue("The choice never closed the card\n${dump()}", waitForGone(By.res("card-title").text(sender), 15_000))
        assertEquals("The press sends the card's choice", 1, calls())
    }

    /** The phone's sound as it stands while a call rings, which the phone's own app sets the same way. */
    private fun ring(rings: Boolean) {
        instrumentation.targetContext.getSystemService(AudioManager::class.java).mode = if (rings) AudioManager.MODE_RINGTONE else AudioManager.MODE_NORMAL
    }

    /**
     * Types with taps on the drawn keyboard, whose words reach the page through its input connection and no key, then pastes
     * from the field's menu. A touch in the page stands for five seconds, so each comes after it and is kept only as a
     * press of its own.
     */
    private fun typeOnTheKeyboard() {
        val field = { CardNodes.topmost(instrumentation).firstOrNull { it.id == "tune" && !it.bounds.isEmpty } }
        val bounds = CardNodes.readUntil(15_000) { CardNodes.reveal(device) { field()?.bounds } }
            ?: throw AssertionError("The card never drew its field\n${CardNodes.tree(instrumentation)}")
        // Copied this early, Android's own note of it, which stands over a small screen's field, is gone before the paste.
        instrumentation.targetContext.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("tune", "wave"))
        device.tapWhenStill(bounds.centerX(), bounds.centerY())
        assertTrue("The keyboard never came up\n${dump()}", CardNodes.waitUntil(WAIT_MS) { CardNodes.keyboard(instrumentation) != null })
        val kept = { home("capture-cards", method = "GET").getString("tune") }
        CardNodes.staysTrue(PRESS_IS_OVER_MS, "The computer kept words nobody typed", 1_000) { kept().isEmpty() }
        val keys = CardNodes.keyboard(instrumentation)!!
        repeat(3) { device.tapWhenStill(keys.centerX(), keys.top + keys.height() * 2 / 5) }
        eventually("The computer never kept what was typed", 10_000) { kept().isNotEmpty() }
        // A menu's Paste writes into the page with no key, no finger on the page and nothing from the keyboard.
        assertTrue("Android's own note of what was copied stayed over the field", waitForGone(By.res(COPIED_NOTE), 20_000))
        val typed = field()?.bounds ?: throw AssertionError("The field left the screen\n${CardNodes.tree(instrumentation)}")
        device.swipe(typed.left + typed.width() / 8, typed.centerY(), typed.left + typed.width() / 8, typed.centerY(), LONG_PRESS_STEPS)
        val paste = requireVisible(By.text("Paste"), "Paste in the field's menu")
        CardNodes.staysTrue(PRESS_IS_OVER_MS, "The computer kept a paste nobody pressed", 1_000) { "wave" !in kept() }
        paste.tapWhenStill()
        eventually("The computer never kept what was pasted", 10_000) { "wave" in kept() }
        back()
        assertTrue("The keyboard stayed up\n${dump()}", CardNodes.waitUntil(WAIT_MS) { CardNodes.keyboard(instrumentation) == null })
    }

    private fun calls(): Int = home("capture-cards", method = "GET").getJSONArray("calls").length()

    /** Words the shown card's own code drew, which one text of many lines holds. */
    private fun says(words: String) {
        eventually("The card never said $words", 30_000) { bodyTexts().any { words in it } }
    }

    private fun press(name: String) {
        val button = { CardNodes.topmost(instrumentation).firstOrNull { it.className == "Button" && it.label == name && !it.bounds.isEmpty } }
        val bounds = CardNodes.readUntil(15_000) { CardNodes.reveal(device) { button()?.bounds } }
            ?: throw AssertionError("The card never drew $name\n${CardNodes.tree(instrumentation)}")
        device.tapWhenStill(bounds.centerX(), bounds.centerY())
    }

    private fun start() {
        press("Start camera and microphone")
        requireVisible(By.res("capture-words").text(PhoneMessages.`captureAsksBoth`()), "the row that asks")
        requireAbsent(STOP, "Nothing is on before Allow")
    }

    private fun again() {
        start()
        tap(ALLOW)
        on(PhoneMessages.`captureOnBoth`())
    }

    private fun on(words: String) = requireVisible(By.res("capture-words").text(words), "the row saying $words", 20_000).also { look("on") }

    private fun devices() = device.executeShellCommand("dumpsys media.camera").let { all ->
        "  phone's camera: ${if (Regex("Active Camera Clients:\\s*\\[\\s*]").containsMatchIn(all)) "closed" else "open"}"
    }

    private fun adb(vararg words: String) = home("lab-adb", body = JSONObject().put("words", org.json.JSONArray(words.toList())).toString())

    private val missed = mutableListOf<String>()

    /** What the phone itself says of a call: the telephone's state, the sound mode, and what is in front. */
    private fun phone(): String {
        val audio = instrumentation.targetContext.getSystemService(android.media.AudioManager::class.java)
        val state = Regex("mCallState=(\\d)").findAll(device.executeShellCommand("dumpsys telephony.registry")).joinToString(",") { it.groupValues[1] }
        return "telephone state $state (1 rings, 2 runs), sound mode ${audio.mode} (1 ringtone, 2 call), ringer ${audio.ringerMode}, front ${device.currentPackageName}, ${devices().trim()}"
    }

    private fun audio(name: String) = keep("audio-$name.txt", device.executeShellCommand("dumpsys audio").toByteArray())

    /** Every quarter second for ten seconds: the call stands, and the row says what it said. */
    private fun stands(round: String, words: String?): Boolean {
        val began = android.os.SystemClock.uptimeMillis()
        while (android.os.SystemClock.uptimeMillis() - began < 10_000) {
            val call = exists(By.res("call-end")) || exists(By.res("call-chip"))
            val said = runCatching { device.findObject(By.res("capture-words"))?.text }.getOrNull()
            if (!call || (words != null && said != words)) {
                // One more look: a redraw can hide both for a moment.
                android.os.SystemClock.sleep(300)
                val still = exists(By.res("call-end")) || exists(By.res("call-chip"))
                val now = runCatching { device.findObject(By.res("capture-words"))?.text }.getOrNull()
                if (!still || (words != null && now != words)) {
                    lines += "  after ${android.os.SystemClock.uptimeMillis() - began} ms: call ${if (still) "on" else "GONE"}, row says $now, problem ${runCatching { device.findObject(By.res("call-problem"))?.text }.getOrNull()}"
                    return false
                }
            }
            android.os.SystemClock.sleep(250)
        }
        lines += "  ten seconds on: the call stands${if (words == null) "" else ", the row still says $words"}"
        return true
    }

    private fun inCall(round: String, first: Boolean = false, before: () -> Unit = {}) {
        step("A call with the first mate and a card that captures: $round")
        val name = round.replace(Regex("[^a-z]+"), "-")
        before()
        if (first) again()
        chromeBack()
        tap(By.res("call-start"))
        requireVisible(By.res("call-end"), "the call", 20_000)
        if (!first) {
            if (!stands(round, null)) { missed += "$round, before the card asked"; audio("$name-dropped-early") }
            start()
            audio("$name-before-allow")
            tap(ALLOW)
        }
        val ok = CardNodes.waitUntil(15_000) { device.findObject(By.res("capture-words"))?.text == PhoneMessages.`captureCallBoth`() }
        lines += "  the row says the call has the microphone: $ok"
        if (!ok || !stands(round, PhoneMessages.`captureCallBoth`())) missed += "$round, once it captured"
        repeat(3) { shot("call-$name-$it"); android.os.SystemClock.sleep(700) }
        audio("$name-after"); look("the end of the round")
        chromeBack()
        if (exists(By.res("call-end"))) tap(By.res("call-end"))
        if (exists(By.res("call-problem-dismiss"))) tap(By.res("call-problem-dismiss"))
        if (exists(STOP)) tap(STOP)
        over(told = false)
    }

    private fun clipInCall() {
        step("A card's own clip, played by a press during a call")
        showCard("Watch the clip")
        chromeBack()
        tap(By.res("call-start"))
        requireVisible(By.res("call-time"), "the call's time", 20_000)
        press("Play the clip")
        says("video: playing, press 1")
        if (!stands("clip", null)) missed += "clip"
        audio("clip"); shot("call-clip"); look("the clip played")
        chromeBack()
        tap(By.res("call-end"))
        showCard(GAME)
    }

    private fun otherAppInCall() {
        step("Another taker of the phone's sound during a call with a card that captures")
        chromeBack()
        tap(By.res("call-start"))
        requireVisible(By.res("call-time"), "the call's time", 20_000)
        start(); tap(ALLOW)
        on(PhoneMessages.`captureCallBoth`())
        val audio = instrumentation.targetContext.getSystemService(AudioManager::class.java)
        val other = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener {}.build()
        lines += "  another taker asks: ${audio.requestAudioFocus(other)} (1 is granted)"
        if (!CardNodes.waitUntil(10_000) { !exists(By.res("call-time")) }) missed += "another taker"
        lines += "  the call is on: ${exists(By.res("call-time"))}, the row says ${device.findObject(By.res("capture-words"))?.text}, the line says ${device.findObject(By.res("call-problem"))?.text}"
        audio("other-taker"); shot("call-other-taker")
        audio.abandonAudioFocusRequest(other)
        tap(STOP); over(told = false)
    }

    private fun dial(operation: Int) = home("lab-phone", body = JSONObject().put("operation", operation).toString()).toString()

    private fun call(whenIt: String, answered: Boolean = false) {
        step("The emulator's own phone call, $whenIt")
        again()
        lines += "  before: ${phone()}"
        lines += "  the emulator rings: ${dial(0)}"
        repeat(4) { CardNodes.waitUntil(2_500) { "closed" in devices() }; lines += "  ringing: ${phone()}" }
        shot("call-${whenIt.replace(' ', '-')}")
        if (!Regex("mCallState=1").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry"))) missed += "$whenIt, the phone never rang"
        if ("closed" !in devices()) missed += "$whenIt, ringing"
        if (answered) {
            lines += "  accept: ${dial(1)}"
            repeat(2) { CardNodes.waitUntil(2_500) { "closed" in devices() }; lines += "  answered: ${phone()}" }
            if ("closed" !in devices()) missed += "$whenIt, answered"
        }
        lines += "  hang up: ${dial(4)}"
        CardNodes.waitUntil(5_000) { !Regex("mCallState=[12]").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry")) }
        lines += "  hung up: ${phone()}"
        bringBack()
        if (exists(STOP)) tap(STOP)
        over(told = false); quiet()
    }

    private fun quietCall(name: String) {
        step("A phone call $name, left to ring and then answered")
        reach(); showCard(GAME); again()
        lines += "  before: ${phone()}"
        lines += "  the emulator rings: ${dial(0)}"
        repeat(2) { CardNodes.waitUntil(2_500) { "closed" in devices() }; lines += "  ringing: ${phone()}" }
        if (!Regex("mCallState=1").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry"))) missed += "$name, the phone never rang"
        shot("ring-${name.replace(' ', '-')}")
        val answer = device.findObject(By.text("Answer"))
        lines += "  answered by ${if (answer == null) "the phone's call key" else "the notice's Answer"}"
        if (answer == null) device.executeShellCommand("input keyevent KEYCODE_CALL") else answer.click()
        val running = CardNodes.waitUntil(8_000) { Regex("mCallState=2").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry")) }
        if (!running) missed += "$name, never answered"
        CardNodes.waitUntil(3_000) { "closed" in devices() }
        lines += "  answered: ${phone()}"
        shot("answered-${name.replace(' ', '-')}")
        if ("closed" !in devices()) missed += "$name, answered"
        lines += "  hang up: ${dial(4)}"
        CardNodes.waitUntil(5_000) { !Regex("mCallState=[12]").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry")) }
        lines += "  hung up: ${phone()}"
        bringBack()
        if (exists(STOP)) tap(STOP)
        over(told = false); quiet()
    }

    private fun quiet() = CardNodes.staysTrue(3_000, "Something came on by itself") { !exists(STOP) }

    private fun sign(name: String) {
        showCard(GAME)
        again()
        CardNodes.toTop(device)
        repeat(4) {
            val card = device.findObjects(By.res("card-scroll")).maxBy { it.visibleBounds.width() }.visibleBounds
            if (!exists(By.res("capture-chip"))) device.swipe(card.centerX(), card.bottom - 20, card.centerX(), card.top + 20, 30)
        }
        requireVisible(By.res("capture-chip"), "the chip while the row is out of sight")
        look("scrolled")
        lines += "  the small sign: ${device.findObject(By.res("capture-chip"))?.let { it.contentDescription ?: it.text }}; its button: ${device.findObject(By.res("capture-chip-stop"))?.contentDescription}"
        lines += devices()
        shot(name)
        tap(By.res("capture-chip-stop"))
        over()
        lines += devices()
        CardNodes.toTop(device)
    }

    private fun endings() {
        showCard(GAME)
        for ((mode, name) in listOf("VIBRATE" to "on vibrate", "SILENT" to "silenced")) {
            device.executeShellCommand("cmd audio set-ringer-mode $mode")
            try { quietCall(name) } finally { device.executeShellCommand("cmd audio set-ringer-mode NORMAL") }
        }
        step("The walk ended")
    }

    private fun step(words: String) { lines += "\n## ${LocalTime.now().withNano(0)} $words" }

    /** The row as it stands and what the shown card's code drew. */
    private fun look(at: String = "") {
        if (at.isNotEmpty()) lines += "  -- $at"
        val row = runCatching { device.findObjects(By.res(Pattern.compile("capture-.*"))).map { "${it.resourceName} | ${it.text ?: it.contentDescription ?: ""}" } }.getOrDefault(emptyList())
        lines += "  card: ${runCatching { device.findObject(By.res("card-title"))?.text }.getOrNull()}"
        lines += "  row: ${row.ifEmpty { listOf("nothing shown") }.joinToString("; ")}"
        for (words in bodyTexts().filter { ": " in it }) for (line in words.lines()) lines += "  card says: $line"
    }

    private fun asks() {
        requireVisible(ALLOW, "the row that asks", 30_000)
        requireAbsent(STOP, "Something is on before Allow")
    }

    private fun shot(name: String) {
        val bytes = ByteArrayOutputStream()
        instrumentation.uiAutomation.takeScreenshot()?.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        keep("$name.png", bytes.toByteArray())
    }

    private fun keep(name: String, bytes: ByteArray) {
        home("lab-keep", body = JSONObject().put("name", name).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)).toString())
    }

    private fun relaunch() {
        instrumentation.runOnMainSync {
            val monitor = ActivityLifecycleMonitorRegistry.getInstance()
            listOf(Stage.RESUMED, Stage.PAUSED, Stage.STARTED).flatMap { monitor.getActivitiesInStage(it) }.forEach { it.finishAndRemoveTask() }
        }
        waitForStop()
        launch()
        reach()
    }

    private fun swipe(left: Boolean) {
        val title = requireVisible(By.res("card-title"), "the shown card's title").visibleBounds
        val row = requireVisible(By.res("card-row"), "the row of cards").visibleBounds
        val far = row.left + row.width() * 9 / 10
        val near = row.left + row.width() * 3 / 10
        device.swipe(if (left) far else near, title.centerY(), if (left) near else far, title.centerY(), 20)
        CardNodes.awaitSettled()
    }

    private fun webViews(view: View): List<WebView> =
        if (view is WebView) listOf(view) else (view as? ViewGroup)?.children?.flatMap { webViews(it) }?.toList().orEmpty()

    private fun <T> onPages(read: (List<WebView>) -> T): T {
        var answer: T? = null
        instrumentation.runOnMainSync {
            val window = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.window
            answer = read(window?.let { webViews(it.decorView) }.orEmpty())
        }
        return answer!!
    }

    private fun pages(): List<Pair<String, Boolean>> = onPages { all -> all.map { "${it.url} ${it.progress}%" to (it.progress == 100) } }

    private fun pageAsks() {
        val asked = onPages { all ->
            for (page in all) page.evaluateJavascript(
                "window.__lab='waiting';(async()=>{try{const s=await navigator.mediaDevices.getUserMedia({video:true,audio:true});window.__lab='OPENED '+s.getTracks().length}catch(e){window.__lab=(e&&e.name)||String(e)}})()", null)
            all.size
        }
        assertTrue("No page to ask from", asked > 0)
        val answers = mutableListOf<String>()
        CardNodes.waitUntil(15_000) {
            val now = java.util.Collections.synchronizedList(mutableListOf<String>())
            onPages { all -> for (page in all) page.evaluateJavascript("String(window.__lab)") { now += it } }
            Thread.sleep(500)
            answers.clear()
            answers += now.toList()
            answers.size == asked && answers.none { "waiting" in it }
        }
        for (one in answers) lines += "  page itself asks: $one"
        assertTrue("The app's page gave no refusal: $answers", answers.size == asked && answers.all { "NotAllowedError" in it })
    }

    fun cardUsesTheCameraAndMicrophone() {
        launchFresh()
        join()
        val cards = home("capture-cards")
        val (game, sender, player) = listOf("game", "sender", "player").map(cards::getString)
        showCard(game)
        says("ready: yes")

        // Refused, the card hears a website's own error; Allow opens nothing until Android has its answer too.
        start()
        picture("capture-asks")
        tap(NOT_NOW)
        says("start: NotAllowedError")
        assertTrue("The row stayed after Not now\n${dump()}", waitForGone(ALLOW))
        // Not now stands until the card is opened again.
        showCard(player)
        showCard(game)
        start()
        tap(ALLOW)
        repeat(2) { requireVisible(By.res(SYSTEM_ALLOW), "Android's question for each device", 20_000).tapWhenStill() }
        on(PhoneMessages.`captureOnBoth`())
        for (fact in listOf("start: audio live, video live", "camera permission: granted", "canvas: drawn", "sound starts: running", "recorder: recorded", "checks: done"))
            says(fact)
        CardNodes.toTop(device)
        picture("capture-on")

        // Out of sight the row's place is taken by the chip.
        val (across, tall) = device.displayWidth / 2 to device.displayHeight
        device.swipe(across, tall * 3 / 4, across, tall / 4, 30)
        requireVisible(By.res("capture-chip"), "the chip while the row is out of sight")
        requireVisible(By.res("capture-chip-stop"), "the chip's own Stop")
        picture("capture-chip")
        CardNodes.toTop(device)
        assertTrue("The chip stayed beside the row\n${dump()}", waitForGone(By.res("capture-chip")))

        // The row's menu stands over the card and ends nothing, and another camera takes the first one's place.
        tap(By.res("capture-pick-camera"))
        tap(By.res("capture-pick-camera-1"))
        assertTrue("The menu stayed open\n${dump()}", waitForGone(By.res("capture-pick-camera-1")))
        CardNodes.staysTrue(LOOKED_AGAIN_MS, "The row's menu ended the capture") { exists(STOP) }
        on(PhoneMessages.`captureOnBoth`())
        requireVisible(STOP, "Stop, still on after another camera")
        tap(STOP)
        over()

        // Allowed once by Android, the card still asks each time; another tab, a sheet, a ringing phone, the app left and a
        // revision each end it.
        again()
        tab("tasks")
        tab("home")
        over()
        again()
        chromeBack()
        tap(By.res("settings-button"))
        requireVisible(By.res("settings-sheet"), "Settings over the card")
        back()
        assertTrue("Settings stayed open\n${dump()}", waitForGone(By.res("settings-sheet")))
        over()
        again()
        ring(true)
        over()
        ring(false)
        again()
        device.pressHome()
        waitForStop()
        bringBack()
        over()
        again()
        home("capture-revise-card")
        says("Second round.")
        over(told = false)

        // A call has the microphone while it lasts, and only a press gives it back.
        again()
        home("call-voice-picked")
        chromeBack()
        tap(By.res("call-start"))
        on(PhoneMessages.`captureCallBoth`())
        picture("capture-call")
        tap(By.res("call-end"))
        on(PhoneMessages.`captureFreeBoth`())
        tap(By.res("capture-microphone"))
        on(PhoneMessages.`captureOnBoth`())
        tap(STOP)

        // The card's own code sends nothing it heard; a press on its button does.
        showCard(sender)
        press("Start listening")
        tap(ALLOW)
        says("alone refused"); look()
        assertEquals("What the card heard left with no press", 0, calls())
        typeOnTheKeyboard()
        CardNodes.toTop(device)
        tap(STOP)

        showCard(player)
        says("sound before a press: held"); look()
        says("sound in a frame it makes: held")
        press("Play the clip")
        says("sound: running")
        says("video: playing"); look()

        // A card that asks as it loads, next to the newest card: it draws its row as it comes to the front, and again once
        // revised there.
        showCard(sender)
        val early = home("capture-early-card").getString("title")
        showCard(early)
        requireVisible(ALLOW, "the row of a card that asked beside the shown one", 15_000)
        tap(NOT_NOW)
        says("early: NotAllowedError")
        // Not now stands for a revision too, until the card is opened again.
        showCard(player)
        showCard(early)
        home("capture-early-card")
        says("early: waiting")
        tap(ALLOW)
        says("early: opened")
        tap(STOP)

        showCard(sender)
        press("Send what it heard")
        assertTrue("The choice never closed the card\n${dump()}", waitForGone(By.res("card-title").text(sender), 15_000))
        assertEquals("The press sends the card's choice", 1, calls())
    }

    /** The phone's sound as it stands while a call rings, which the phone's own app sets the same way. */
    private fun ring(rings: Boolean) {
        instrumentation.targetContext.getSystemService(AudioManager::class.java).mode = if (rings) AudioManager.MODE_RINGTONE else AudioManager.MODE_NORMAL
    }

    /**
     * Types with taps on the drawn keyboard, whose words reach the page through its input connection and no key, then pastes
     * from the field's menu. A touch in the page stands for five seconds, so each comes after it and is kept only as a
     * press of its own.
     */
    private fun typeOnTheKeyboard() {
        val field = { CardNodes.topmost(instrumentation).firstOrNull { it.id == "tune" && !it.bounds.isEmpty } }
        val bounds = CardNodes.readUntil(15_000) { CardNodes.reveal(device) { field()?.bounds } }
            ?: throw AssertionError("The card never drew its field\n${CardNodes.tree(instrumentation)}")
        // Copied this early, Android's own note of it, which stands over a small screen's field, is gone before the paste.
        instrumentation.targetContext.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("tune", "wave"))
        device.tapWhenStill(bounds.centerX(), bounds.centerY())
        assertTrue("The keyboard never came up\n${dump()}", CardNodes.waitUntil(WAIT_MS) { CardNodes.keyboard(instrumentation) != null })
        val kept = { home("capture-cards", method = "GET").getString("tune") }
        CardNodes.staysTrue(PRESS_IS_OVER_MS, "The computer kept words nobody typed", 1_000) { kept().isEmpty() }
        val keys = CardNodes.keyboard(instrumentation)!!
        repeat(3) { device.tapWhenStill(keys.centerX(), keys.top + keys.height() * 2 / 5) }
        eventually("The computer never kept what was typed", 10_000) { kept().isNotEmpty() }
        // A menu's Paste writes into the page with no key, no finger on the page and nothing from the keyboard.
        assertTrue("Android's own note of what was copied stayed over the field", waitForGone(By.res(COPIED_NOTE), 20_000))
        val typed = field()?.bounds ?: throw AssertionError("The field left the screen\n${CardNodes.tree(instrumentation)}")
        device.swipe(typed.left + typed.width() / 8, typed.centerY(), typed.left + typed.width() / 8, typed.centerY(), LONG_PRESS_STEPS)
        val paste = requireVisible(By.text("Paste"), "Paste in the field's menu")
        CardNodes.staysTrue(PRESS_IS_OVER_MS, "The computer kept a paste nobody pressed", 1_000) { "wave" !in kept() }
        paste.tapWhenStill()
        eventually("The computer never kept what was pasted", 10_000) { "wave" in kept() }
        back()
        assertTrue("The keyboard stayed up\n${dump()}", CardNodes.waitUntil(WAIT_MS) { CardNodes.keyboard(instrumentation) == null })
    }

    private fun calls(): Int = home("capture-cards", method = "GET").getJSONArray("calls").length()

    /** Words the shown card's own code drew, which one text of many lines holds. */
    private fun says(words: String) {
        eventually("The card never said $words", 30_000) { bodyTexts().any { words in it } }
    }

    private fun press(name: String) {
        val button = { CardNodes.topmost(instrumentation).firstOrNull { it.className == "Button" && it.label == name && !it.bounds.isEmpty } }
        val bounds = CardNodes.readUntil(15_000) { CardNodes.reveal(device) { button()?.bounds } }
            ?: throw AssertionError("The card never drew $name\n${CardNodes.tree(instrumentation)}")
        device.tapWhenStill(bounds.centerX(), bounds.centerY())
    }

    private fun start() {
        press("Start camera and microphone")
        requireVisible(By.res("capture-words").text(PhoneMessages.`captureAsksBoth`()), "the row that asks")
        requireAbsent(STOP, "Nothing is on before Allow")
    }

    private fun again() {
        start()
        tap(ALLOW)
        on(PhoneMessages.`captureOnBoth`())
    }

    private fun on(words: String) = requireVisible(By.res("capture-words").text(words), "the row saying $words", 20_000).also { look("on") }

    private fun devices() = device.executeShellCommand("dumpsys media.camera").let { all ->
        "  phone's camera: ${if (Regex("Active Camera Clients:\\s*\\[\\s*]").containsMatchIn(all)) "closed" else "open"}"
    }

    private fun adb(vararg words: String) = home("lab-adb", body = JSONObject().put("words", org.json.JSONArray(words.toList())).toString())

    private val missed = mutableListOf<String>()

    /** What the phone itself says of a call: the telephone's state, the sound mode, and what is in front. */
    private fun phone(): String {
        val audio = instrumentation.targetContext.getSystemService(android.media.AudioManager::class.java)
        val state = Regex("mCallState=(\\d)").findAll(device.executeShellCommand("dumpsys telephony.registry")).joinToString(",") { it.groupValues[1] }
        return "telephone state $state (1 rings, 2 runs), sound mode ${audio.mode} (1 ringtone, 2 call), ringer ${audio.ringerMode}, front ${device.currentPackageName}, ${devices().trim()}"
    }

    private fun audio(name: String) = keep("audio-$name.txt", device.executeShellCommand("dumpsys audio").toByteArray())

    /** Every quarter second for ten seconds: the call stands, and the row says what it said. */
    private fun stands(round: String, words: String?): Boolean {
        val began = android.os.SystemClock.uptimeMillis()
        while (android.os.SystemClock.uptimeMillis() - began < 10_000) {
            val call = exists(By.res("call-end")) || exists(By.res("call-chip"))
            val said = runCatching { device.findObject(By.res("capture-words"))?.text }.getOrNull()
            if (!call || (words != null && said != words)) {
                // One more look: a redraw can hide both for a moment.
                android.os.SystemClock.sleep(300)
                val still = exists(By.res("call-end")) || exists(By.res("call-chip"))
                val now = runCatching { device.findObject(By.res("capture-words"))?.text }.getOrNull()
                if (!still || (words != null && now != words)) {
                    lines += "  after ${android.os.SystemClock.uptimeMillis() - began} ms: call ${if (still) "on" else "GONE"}, row says $now, problem ${runCatching { device.findObject(By.res("call-problem"))?.text }.getOrNull()}"
                    return false
                }
            }
            android.os.SystemClock.sleep(250)
        }
        lines += "  ten seconds on: the call stands${if (words == null) "" else ", the row still says $words"}"
        return true
    }

    private fun inCall(round: String, first: Boolean = false, before: () -> Unit = {}) {
        step("A call with the first mate and a card that captures: $round")
        val name = round.replace(Regex("[^a-z]+"), "-")
        before()
        if (first) again()
        chromeBack()
        tap(By.res("call-start"))
        requireVisible(By.res("call-end"), "the call", 20_000)
        if (!first) {
            if (!stands(round, null)) { missed += "$round, before the card asked"; audio("$name-dropped-early") }
            start()
            audio("$name-before-allow")
            tap(ALLOW)
        }
        val ok = CardNodes.waitUntil(15_000) { device.findObject(By.res("capture-words"))?.text == PhoneMessages.`captureCallBoth`() }
        lines += "  the row says the call has the microphone: $ok"
        if (!ok || !stands(round, PhoneMessages.`captureCallBoth`())) missed += "$round, once it captured"
        repeat(3) { shot("call-$name-$it"); android.os.SystemClock.sleep(700) }
        audio("$name-after"); look("the end of the round")
        chromeBack()
        if (exists(By.res("call-end"))) tap(By.res("call-end"))
        if (exists(By.res("call-problem-dismiss"))) tap(By.res("call-problem-dismiss"))
        if (exists(STOP)) tap(STOP)
        over(told = false)
    }

    private fun clipInCall() {
        step("A card's own clip, played by a press during a call")
        showCard("Watch the clip")
        chromeBack()
        tap(By.res("call-start"))
        requireVisible(By.res("call-time"), "the call's time", 20_000)
        press("Play the clip")
        says("video: playing, press 1")
        if (!stands("clip", null)) missed += "clip"
        audio("clip"); shot("call-clip"); look("the clip played")
        chromeBack()
        tap(By.res("call-end"))
        showCard(GAME)
    }

    private fun otherAppInCall() {
        step("Another taker of the phone's sound during a call with a card that captures")
        chromeBack()
        tap(By.res("call-start"))
        requireVisible(By.res("call-time"), "the call's time", 20_000)
        start(); tap(ALLOW)
        on(PhoneMessages.`captureCallBoth`())
        val audio = instrumentation.targetContext.getSystemService(AudioManager::class.java)
        val other = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener {}.build()
        lines += "  another taker asks: ${audio.requestAudioFocus(other)} (1 is granted)"
        if (!CardNodes.waitUntil(10_000) { !exists(By.res("call-time")) }) missed += "another taker"
        lines += "  the call is on: ${exists(By.res("call-time"))}, the row says ${device.findObject(By.res("capture-words"))?.text}, the line says ${device.findObject(By.res("call-problem"))?.text}"
        audio("other-taker"); shot("call-other-taker")
        audio.abandonAudioFocusRequest(other)
        tap(STOP); over(told = false)
    }

    private fun dial(operation: Int) = home("lab-phone", body = JSONObject().put("operation", operation).toString()).toString()

    private fun call(whenIt: String, answered: Boolean = false) {
        step("The emulator's own phone call, $whenIt")
        again()
        lines += "  before: ${phone()}"
        lines += "  the emulator rings: ${dial(0)}"
        repeat(4) { CardNodes.waitUntil(2_500) { "closed" in devices() }; lines += "  ringing: ${phone()}" }
        shot("call-${whenIt.replace(' ', '-')}")
        if (!Regex("mCallState=1").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry"))) missed += "$whenIt, the phone never rang"
        if ("closed" !in devices()) missed += "$whenIt, ringing"
        if (answered) {
            lines += "  accept: ${dial(1)}"
            repeat(2) { CardNodes.waitUntil(2_500) { "closed" in devices() }; lines += "  answered: ${phone()}" }
            if ("closed" !in devices()) missed += "$whenIt, answered"
        }
        lines += "  hang up: ${dial(4)}"
        CardNodes.waitUntil(5_000) { !Regex("mCallState=[12]").containsMatchIn(device.executeShellCommand("dumpsys telephony.registry")) }
        lines += "  hung up: ${phone()}"
        bringBack()
        if (exists(STOP)) tap(STOP)
        over(told = false); quiet()
    }

    private fun quiet() = CardNodes.staysTrue(3_000, "Something came on by itself") { !exists(STOP) }

    private fun sign(name: String) {
        showCard(GAME)
        again()
        CardNodes.toTop(device)
        repeat(4) {
            val card = device.findObjects(By.res("card-scroll")).maxBy { it.visibleBounds.width() }.visibleBounds
            if (!exists(By.res("capture-chip"))) device.swipe(card.centerX(), card.bottom - 20, card.centerX(), card.top + 20, 30)
        }
        requireVisible(By.res("capture-chip"), "the chip while the row is out of sight")
        look("scrolled")
        lines += "  the small sign: ${device.findObject(By.res("capture-chip"))?.let { it.contentDescription ?: it.text }}; its button: ${device.findObject(By.res("capture-chip-stop"))?.contentDescription}"
        lines += devices()
        shot(name)
        tap(By.res("capture-chip-stop"))
        over()
        lines += devices()
        CardNodes.toTop(device)
    }

    private fun endings() {
        showCard(GAME)
        step("The largest text size")
        device.executeShellCommand("settings put system font_scale 2.0")
        try { reach(); sign("sign-largest") } finally { device.executeShellCommand("settings put system font_scale 1.0") }

        reach()
        val audio = instrumentation.targetContext.getSystemService(android.media.AudioManager::class.java)
        val ringer = audio.ringerMode
        device.executeShellCommand("cmd notification set_dnd priority")
        device.executeShellCommand("cmd audio set-ringer-mode SILENT")
        lines += "  ringer mode now ${audio.ringerMode}, was $ringer"
        call("with the phone silenced", answered = true)
        device.executeShellCommand("cmd audio set-ringer-mode NORMAL")
        device.executeShellCommand("cmd notification set_dnd off")

        step("Put the card aside during a capture")
        reach()
        showCard(GAME)
        again()
        chromeBack()
        tap(By.res("card-aside"))
        over(told = false)
        assertTrue("The card stayed", waitForGone(By.res("card-title").text(GAME), 15_000))
        look("after it was put aside")
        lines += devices()
        step("The walk ended")
    }

    private fun over(told: Boolean = true) {
        assertTrue("The row still says it is on\n${dump()}", waitForGone(STOP))
        requireAbsent(By.res("capture-chip"), "The chip outlived the capture")
        if (told) says("video ended")
        look("over")
    }

    private companion object {
        const val REFUSED_FIVE = "five asks: NotAllowedError NotAllowedError NotAllowedError NotAllowedError NotAllowedError"
        const val GAME = "Play the face and hum game"
        val ALLOW = By.res("capture-allow")
        val NOT_NOW = By.res("capture-not-now")
        val STOP = By.res("capture-stop-button")
        /** Past the look at what covers the card, four times a second, which would have ended the capture by now. */
        const val LOOKED_AGAIN_MS = 1_000L
        const val PRESS_IS_OVER_MS = 6_000L
        const val LONG_PRESS_STEPS = 200
        const val COPIED_NOTE = "com.android.systemui:id/clipboard_ui"
        const val SYSTEM_ALLOW = "com.android.permissioncontroller:id/permission_allow_foreground_only_button"
    }
}
