import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/**
 * D8: what a release build logs. Every Log.w, Log.e, Log.i, Log.wtf and Log.println in shipped code passes a tag and one
 * message, never a throwable, and the message interpolates only a type, an HTTP code, or a qualified id in
 * [LogHygiene.ALLOWED].
 */
class LogHygieneTest {
    // build-logic/convention's tests run in that directory.
    private val repo = File("../..").canonicalFile

    @Test
    fun shippedWarningsAndErrorsCarryNoThrowableAndNoPersonalData() {
        val problems = shippedSources().flatMap { file ->
            LogHygiene.problems(file.readText()).map { "${file.relativeTo(repo)}: $it" }
        }
        assertWithMessage(problems.joinToString("\n")).that(problems).isEmpty()
    }

    @Test
    fun theScanReachesTheShippedCode() {
        val sources = shippedSources()
        assertThat(sources.map { it.name }).contains("CalendarSync.kt")
        assertThat(sources.map { it.name }).contains("HomeAssistantClient.kt")
        assertThat(sources.map { it.name }).contains("HomeAssistant.kt")
        assertThat(sources.map { it.name }).contains("OtherIntegrationsPage.kt")
        assertThat(sources.map { it.name }).contains("HomeAssistantLinking.kt")
        assertThat(sources.map { it.name }).contains("HooverSettings.kt")
        assertThat(sources.map { it.name }).contains("HooverRow.kt")
        assertThat(sources.map { it.name }).contains("HeatingSettings.kt")
        assertThat(sources.map { it.name }).contains("HaHooverSystem.kt")
        assertThat(sources.map { it.name }).contains("HaPlugSystem.kt")
        assertThat(sources.map { it.name }).contains("HaHeatingSystem.kt")
        assertThat(sources.map { it.name }).contains("HolidayHouse.kt")
        assertThat(sources.map { it.name }).contains("HolidaySettings.kt")
        assertThat(sources.map { it.name }).contains("ModesStore.kt")
        assertThat(sources.map { it.name }).contains("StoredModesHouse.kt")
        assertThat(sources.map { it.name }).contains("MusicHouseSeam.kt")
        assertThat(sources.map { it.name }).contains("LightsModes.kt")
        assertThat(sources.map { it.name }).contains("HolidayActions.kt")
        assertThat(sources.map { it.name }).contains("HolidayTile.kt")
        assertThat(sources.map { it.name }).contains("HolidaySheet.kt")
        assertThat(sources.map { it.name }).contains("StoredModeActions.kt")
        assertThat(sources.map { it.name }).contains("ModeRefusal.kt")
        assertThat(sources.map { it.name }).contains("ModePlugs.kt")
        assertThat(sources.map { it.name }).contains("StoredModeTile.kt")
        assertThat(sources.map { it.name }).contains("ModesShelf.kt")
        assertThat(sources.map { it.name }).contains("StoredModePage.kt")
        assertThat(sources.map { it.name }).contains("ModeMusicSection.kt")
        assertThat(sources.map { it.name }).contains("ModeLightsSection.kt")
        assertThat(sources.map { it.name }).contains("ModePlugsSection.kt")
        assertThat(sources.map { it.name }).contains("PlugSettings.kt")
        assertThat(sources.map { it.name }).contains("PlugsHouse.kt")
        assertThat(sources.map { it.name }).contains("PlugActions.kt")
        assertThat(sources.map { it.name }).contains("PlugsSection.kt")
        assertThat(sources.map { it.name }).contains("MidSussexBinsProvider.kt")
        assertThat(sources.map { it.name }).contains("Camera2Frames.kt")
        assertThat(sources.map { it.name }).contains("Presence.kt")
        assertThat(sources.map { it.name }).contains("RemindersEngine.kt")
        // 77 calls when written; a floor well below that still fails if the scan stops finding them.
        assertThat(sources.sumOf { LogHygiene.callCount(it.readText()) }).isAtLeast(50)
    }

    @Test
    fun aThrowableArgumentIsCaught() {
        assertThat(LogHygiene.problems("""Log.w(TAG, "Couldn't save", e)""")).hasSize(1)
        assertThat(LogHygiene.problems("""Log.wtf(TAG, "Couldn't save", e)""")).hasSize(1)
    }

    @Test
    fun anInterpolatedNameOrABareLocalIsCaught() {
        assertThat(LogHygiene.problems("""Log.e(TAG, "Couldn't add ${'$'}{person.name}")""")).hasSize(1)
        assertThat(LogHygiene.problems("""Log.e(TAG, "Couldn't read ${'$'}id")""")).hasSize(1)
        assertThat(LogHygiene.problems("""Log.println(Log.WARN, TAG, "Couldn't read ${'$'}email")""")).hasSize(1)
    }

    @Test
    fun anExpressionThatOnlyEndsWellIsCaught() {
        assertThat(LogHygiene.problems("""Log.w(TAG, "x ${'$'}{person.name + answer.code}")""")).hasSize(1)
        assertThat(LogHygiene.problems("""Log.w(TAG, "x ${'$'}{if (a) email else e::class.simpleName}")""")).hasSize(1)
    }

    @Test
    fun aMessageThatIsNotAStringIsCaught() {
        assertThat(LogHygiene.problems("""Log.w(TAG, message)""")).hasSize(1)
    }

    @Test
    fun anInfoLineIsChecked() {
        assertThat(LogHygiene.problems("""Log.i(TAG, "x ${'$'}name")""")).hasSize(1)
        assertThat(LogHygiene.problems("""Log.i(TAG, "Birthday look on, people: ${'$'}{names.size}")""")).isEmpty()
    }

    @Test
    fun theBinsLinesPass() {
        assertThat(LogHygiene.problems("""Log.i(TAG, "Bins read: ${'$'}{collections.size} collections")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.w(TAG, "Bins read failed: ${'$'}{failed.kind.name}")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.i(TAG, "Bins read for ${'$'}{conn.config}")""")).hasSize(1)
    }

    @Test
    fun theRemindersLinesPass() {
        val d = "$"
        assertThat(LogHygiene.problems("""Log.i(TAG, "due ${d}{dues.size}")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.i(TAG, "card up 1 of ${d}{open.size}")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.i(TAG, "held ${d}{held.word}")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.w(TAG, "A pass failed (${d}{e::class.simpleName})")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.i(TAG, "due ${d}{reminder.words}")""")).hasSize(1)
        assertThat(LogHygiene.problems("""Log.i(TAG, "due at ${d}{due.dueAtMillis}")""")).hasSize(1)
    }

    @Test
    fun theCameraLinesPass() {
        val d = "$"
        assertThat(
            LogHygiene.problems(
                """Log.w(TAG, "The camera opened at ${d}{size.first}x${d}{size.second}, ${d}{rates.first}-${d}{rates.last} fps, off: ${d}{quietNames(off)}")""",
            ),
        ).isEmpty()
        assertThat(LogHygiene.problems("""Log.w(TAG, "The camera stopped (CameraError ${d}{e.code})")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.w(TAG, "The camera stopped (${d}{e::class.simpleName})")""")).isEmpty()
        assertThat(LogHygiene.problems("""Log.w(TAG, "The camera opened, off: ${d}{off}")""")).hasSize(1)
    }

    @Test
    fun aTypeACodeAndAnAllowedIdPassAndDebugLinesAreNotChecked() {
        val source = """
            Log.w(TAG, "${'$'}{conn.id}: answered ${'$'}{answer.code} (${'$'}{e::class.simpleName})")
            Log.e(TAG, "first part " +
                "second (${'$'}{it::class.simpleName})")
            Log.println(Log.WARN, TAG, "${'$'}{conn.id}: fixed words")
            Log.d(TAG, "stripped from release: ${'$'}{person.name}", e)
        """.trimIndent()
        assertThat(LogHygiene.problems(source)).isEmpty()
    }

    private fun shippedSources(): List<File> = repo.walkTopDown()
        .onEnter { it.name !in setOf("build", ".gradle", ".git", "build-logic") }
        .filter { it.isFile && it.extension == "kt" }
        .filter { f -> SHIPPED.any { "${File.separator}src${File.separator}$it${File.separator}" in f.path } }
        .toList()

    private companion object {
        /** Source sets that reach a release build. */
        val SHIPPED = listOf("main", "release")
    }
}

/** Finds the Log.w, Log.e, Log.wtf and Log.println calls in Kotlin source and says what is wrong with each. */
internal object LogHygiene {
    /**
     * Qualified ids and fixed words a message may interpolate (plan review 10: never a bare local, whose meaning the
     * line can't show): never a name, email, place, PIN, coordinates or zone.
     *
     * `post.captureLine` is Check Ring's notifications (`RingReader.kt`), the spec's one exception (5 §6): off by default,
     * on for 30 minutes at most.
     *
     * `command.name` is a music command's name (`MusicCommand`, 6 §6: the command and its outcome only).
     *
     * `service.displayName` is the Google API's fixed name, "Google Calendar" or "Google Tasks" (`core/google`); `this.logName` is the same, as the connect flow says it ("Google" or "Google Tasks").
     *
     * `heat.*` are the tablet's thermal status and battery numbers (8 §4.7).
     *
     * `step.name` is a Holiday mode step's name (`HolidayStep`: LIGHTS_ON, ECO_ON, PLUGS_ON, HOOVER, ECO_OFF), never a date (11 §6).
     *
     * `own.logName` and `this.logName` in `ModePlugs` are how a mode is logged, "Holiday" or "a stored mode", never its name or id (15b §5).
     *
     * `after.screen.name` is the screen's fixed state (`DisplayState`); `names.size` is how many people have a birthday today, never who (`SeasonalThemes`, 16 §3.2).
     *
     * `source.sound.key` is a built-in sound's fixed key (`BuiltInSound`); a tablet sound is logged as "a tablet sound" (18).
     *
     * `collections.size` is how many collection days a bins read found, never the address or a date (17 §3.7); `failed.kind.name`
     * is the step a bins read or connect failed at (`BinsReadFailed.kind`).
     *
     * `failuresPhrase(failedInARow)` is "n failures" for the count `FailureRun.succeeded()` returned, always named so at the call site (19 §5).
     *
     * `e.reasonWord()` is Google's fixed reason word, such as rateLimitExceeded, or null; never free text (19 §5).
     *
     * `mark.elapsedNow().inWholeMilliseconds` is how long the doorbell's layout read took (19 §3.2).
     *
     * `dues.size`, `open.size` and `held.word` are the reminders engine's counts and its fixed reason (away, holiday, night, ring), never the words, a name, a person id or a chosen time (`RemindersEngine`, 22 §6).
     *
     * `failedStep` is `RemindersEngine.guarded`'s fixed opening words, "A pass" or "A bins write".
     *
     * `size.first`, `size.second`, `rates.first` and `rates.last` are the camera's size and frame-rate range, and `quietNames(off)` the modes turned off (19 §4.1).
     *
     * `why.name` is why a recipe page's fetch was refused (`FetchRefusal`) or its page couldn't be read (`PageFailure`), a fixed enum name, never the link or its host (24 §5.3).
     *
     * `recipes.size` is how many recipes a read of the Recipes list found, and `taken.count` how many tasks a pass wrote or added: counts, never a name or a link (`RecipeIntake`, 24 §7).
     *
     * `kept` is how many recipe photos a pass kept, a count, never a name, link or path (`RecipeIntake`, 24b).
     */
    val ALLOWED = setOf(
        "cap.id", "conn.id", "connection.id", "connection.providerId", "change.connectionId", "change.kind", "it.descriptor.id",
        "step.id", "stored.connection.id", "this.id", "this.kind", "kind.name", "this.failedDrains", "this.reason",
        "answer.reason", "what.label", "service.displayName", "this.logName", "request.method", "pathTemplate(request.url)", "grant.scopes.size", "CALENDAR_SCOPES.size",
        "post.captureLine", "reading.outcome", "command.name", "heat.status", "heat.batteryTenths", "heat.batteryPercent",
        "step.name", "own.logName", "source.sound.key", "after.screen.name", "names.size",
        "collections.size", "failed.kind.name", "failuresPhrase(failedInARow)", "e.reasonWord()", "mark.elapsedNow().inWholeMilliseconds",
        "size.first", "size.second", "rates.first", "rates.last", "quietNames(off)",
        "dues.size", "open.size", "held.word", "failedStep", "why.name",
        "recipes.size", "taken.count", "kept",
    )

    private val CALL = Regex("""\bLog\.(w|e|i|wtf|println)\(""")
    private val TEMPLATE = Regex("""\$\{([^}]*)\}|\$([A-Za-z_][A-Za-z0-9_]*)""")

    fun callCount(source: String): Int = CALL.findAll(source).count()

    fun problems(source: String): List<String> = CALL.findAll(source).mapNotNull { match ->
        val line = source.substring(0, match.range.first).count { it == '\n' } + 1
        val args = arguments(source, match.range.last + 1)
        // Log.println(priority, tag, message): the same rule after its priority.
        problem(if (match.groupValues[1] == "println") args.drop(1) else args)?.let { "line $line: $it" }
    }.toList()

    private fun problem(args: List<String>): String? {
        if (args.size != 2) return "passes ${args.size} arguments after any priority: a tag and one message only, never a throwable"
        val message = args[1]
        val literals = literals(message)
        if (literals.isEmpty() || message.without(literals).any { it != '+' && !it.isWhitespace() }) {
            return "the message must be string literals"
        }
        val bad = literals
            .flatMap { r -> TEMPLATE.findAll(message.substring(r)).map { it.groupValues[1].ifEmpty { it.groupValues[2] } } }
            .filterNot(::allowed)
        return if (bad.isEmpty()) null else "interpolates ${bad.joinToString()}: only ::class.simpleName, a .code or a qualified id in LogHygiene.ALLOWED"
    }

    private val TYPE_OR_CODE = Regex("""[A-Za-z_][A-Za-z0-9_.]*(\.code|::class\.simpleName)""")

    private fun allowed(expression: String): Boolean = expression.trim().let { TYPE_OR_CODE.matches(it) || it in ALLOWED }

    /** The top-level arguments of the call whose "(" ends just before [from]. */
    private fun arguments(source: String, from: Int): List<String> {
        val args = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0
        var i = from
        while (i < source.length) {
            val c = source[i]
            if (c == '"') {
                val end = stringEnd(source, i)
                current.append(source, i, end)
                i = end
                continue
            }
            when (c) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth == 0) {
                    args += current.toString().trim()
                    return args
                } else {
                    depth--
                }
                ',' -> if (depth == 0) {
                    args += current.toString().trim()
                    current.clear()
                    i++
                    continue
                }
            }
            current.append(c)
            i++
        }
        error("A Log call that never closes")
    }

    /** Where the string literals in [text] are. */
    private fun literals(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var i = 0
        while (i < text.length) {
            if (text[i] == '"') {
                val end = stringEnd(text, i)
                ranges += i until end
                i = end
            } else {
                i++
            }
        }
        return ranges
    }

    /** Just past the string literal that starts at [start], plain or raw, stepping over `${…}` templates. */
    private fun stringEnd(text: String, start: Int): Int {
        val raw = text.startsWith("\"\"\"", start)
        var i = start + if (raw) 3 else 1
        while (i < text.length) {
            when {
                !raw && text[i] == '\\' -> i += 2
                text.startsWith("\${", i) -> {
                    var depth = 1
                    i += 2
                    while (depth > 0) {
                        when (text[i]) {
                            '{' -> depth++
                            '}' -> depth--
                            '"' -> i = stringEnd(text, i) - 1
                        }
                        i++
                    }
                }
                raw && text.startsWith("\"\"\"", i) -> return i + 3
                !raw && text[i] == '"' -> return i + 1
                else -> i++
            }
        }
        error("A string that never closes")
    }

    private fun String.without(ranges: List<IntRange>): String {
        val out = StringBuilder()
        var from = 0
        ranges.forEach { r ->
            out.append(this, from, r.first)
            from = r.last + 1
        }
        out.append(this, from, length)
        return out.toString()
    }
}
