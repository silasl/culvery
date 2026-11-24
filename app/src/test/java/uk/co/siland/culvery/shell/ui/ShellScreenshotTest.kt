package uk.co.siland.culvery.shell.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode
import uk.co.siland.culvery.capability.calendar.DayUi
import uk.co.siland.culvery.capability.calendar.EventRef
import uk.co.siland.culvery.capability.calendar.EventUi
import uk.co.siland.culvery.capability.calendar.ui.ComingUpCard
import uk.co.siland.culvery.capability.calendar.ui.TodayCard
import uk.co.siland.culvery.capability.door.ui.DoorCard
import uk.co.siland.culvery.capability.door.ui.DoorCardUi
import uk.co.siland.culvery.capability.lights.LightRoom
import uk.co.siland.culvery.capability.lights.LightScene
import uk.co.siland.culvery.capability.lights.ui.HouseActions
import uk.co.siland.culvery.capability.lights.ui.LightsCard
import uk.co.siland.culvery.capability.lights.ui.LightsTab
import uk.co.siland.culvery.capability.lights.ui.MainRoomActions
import uk.co.siland.culvery.capability.lights.ui.RoomActions
import uk.co.siland.culvery.capability.music.HomePick
import uk.co.siland.culvery.capability.music.NowPlaying
import uk.co.siland.culvery.capability.music.PlayState
import uk.co.siland.culvery.capability.music.SpeakerGroup
import uk.co.siland.culvery.capability.music.SpeakerRoom
import uk.co.siland.culvery.capability.music.ui.ArtSource
import uk.co.siland.culvery.capability.music.ui.GroupActions
import uk.co.siland.culvery.capability.music.ui.LocalArtSource
import uk.co.siland.culvery.capability.music.ui.MusicCard
import uk.co.siland.culvery.capability.music.ui.MusicTab
import uk.co.siland.culvery.capability.shopping.SAMPLE_DESCRIPTOR
import uk.co.siland.culvery.capability.shopping.SampleShoppingProvider
import uk.co.siland.culvery.capability.shopping.ShoppingActions
import uk.co.siland.culvery.capability.shopping.ShoppingCapability
import uk.co.siland.culvery.capability.shopping.ShoppingChecks
import uk.co.siland.culvery.capability.shopping.ShoppingConnections
import uk.co.siland.culvery.capability.shopping.ShoppingDrainLoop
import uk.co.siland.culvery.capability.shopping.ShoppingFocus
import uk.co.siland.culvery.capability.shopping.ShoppingHealth
import uk.co.siland.culvery.capability.shopping.ShoppingItem
import uk.co.siland.culvery.capability.shopping.ShoppingLearning
import uk.co.siland.culvery.capability.shopping.ShoppingLock
import uk.co.siland.culvery.capability.shopping.ShoppingStore
import uk.co.siland.culvery.capability.shopping.ShoppingSync
import uk.co.siland.culvery.capability.shopping.ShoppingView
import uk.co.siland.culvery.capability.shopping.db.ShoppingDatabase
import uk.co.siland.culvery.capability.shopping.recipes.RecipeFiles
import uk.co.siland.culvery.capability.shopping.recipes.RecipePhotoFiles
import uk.co.siland.culvery.capability.shopping.recipes.RecipeIntake
import uk.co.siland.culvery.capability.shopping.recipes.RecipeStore
import uk.co.siland.culvery.capability.shopping.recipes.RecipesView
import uk.co.siland.culvery.capability.weather.Condition
import uk.co.siland.culvery.capability.weather.DailyWeather
import uk.co.siland.culvery.capability.weather.HeaderWeather
import uk.co.siland.culvery.capability.weather.ui.WeatherHeaderItem
import uk.co.siland.culvery.core.access.AccessControl
import uk.co.siland.culvery.core.access.Authorised
import uk.co.siland.culvery.core.access.Identified
import uk.co.siland.culvery.core.access.PinError
import uk.co.siland.culvery.core.access.PinReason
import uk.co.siland.culvery.core.access.Refusal
import uk.co.siland.culvery.core.access.ui.PinPadSheet
import uk.co.siland.culvery.core.household.Person
import uk.co.siland.culvery.core.household.PersonId
import uk.co.siland.culvery.core.plugin.AlertHandle
import uk.co.siland.culvery.core.plugin.AlertHost
import uk.co.siland.culvery.core.plugin.CLOSING_WARNING_MS
import uk.co.siland.culvery.core.plugin.Connection
import uk.co.siland.culvery.core.plugin.HeaderItem
import uk.co.siland.culvery.core.plugin.HomeCard
import uk.co.siland.culvery.core.plugin.HomeCardPlacer
import uk.co.siland.culvery.core.plugin.HomeCardSize
import uk.co.siland.culvery.core.plugin.HouseholdClock
import uk.co.siland.culvery.core.plugin.LocalShellNavigator
import uk.co.siland.culvery.core.plugin.RailBadge
import uk.co.siland.culvery.core.plugin.ScreenLit
import uk.co.siland.culvery.core.plugin.ToastAction
import uk.co.siland.culvery.core.plugin.Toaster
import uk.co.siland.culvery.core.plugin.TrayButton
import uk.co.siland.culvery.core.plugin.TrayWidth
import uk.co.siland.culvery.core.plugin.WallClock
import uk.co.siland.culvery.core.plugin.test.FakeUserActivity
import uk.co.siland.culvery.core.plugin.test.RecordingNavigator
import uk.co.siland.culvery.core.ui.Birthday
import uk.co.siland.culvery.core.ui.ConfettiBurst
import uk.co.siland.culvery.core.ui.Culvery
import uk.co.siland.culvery.core.ui.CulveryTheme
import uk.co.siland.culvery.core.ui.HhCard
import uk.co.siland.culvery.core.ui.HhType
import uk.co.siland.culvery.core.ui.HouseModeThirdTile
import uk.co.siland.culvery.core.ui.Icons
import uk.co.siland.culvery.core.ui.PersonPalette
import uk.co.siland.culvery.core.ui.SeasonalTheme
import uk.co.siland.culvery.core.ui.WithFontScale
import uk.co.siland.culvery.core.ui.test.AfterTheScreen
import uk.co.siland.culvery.shell.SessionUi
import uk.co.siland.culvery.shell.ShellUiState
import uk.co.siland.culvery.shell.TabItem
import uk.co.siland.culvery.shell.ToastMessage

/** How many modes the tray's first row draws (18 §4.1). */
private const val TRAY_MODES = 2

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShellScreenshotTest {
    @get:Rule(order = 0) val closing = AfterTheScreen {
        shoppingScope.cancel()
        shoppingDb?.close()
    }
    @get:Rule(order = 1) val compose = createComposeRule()

    private val at = LocalDateTime.of(2026, 9, 23, 11, 54)

    private val shoppingScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var shoppingDb: ShoppingDatabase? = null

    private val alex = Person(PersonId("alex"), "Alex", 0xFF4CB387)
    private val sam = Person(PersonId("sam"), "Sam", 0xFF5B9BE0)
    private val mia = Person(PersonId("mia"), "Mia", 0xFFE07BA8)

    private fun event(title: String, time: String, person: Person, recurring: Boolean = false) = EventUi(
        EventRef("sample", "family", title), title, time, time.substringBefore('–'), listOf(person),
        allDay = false, recurring = recurring, startSort = 0,
    )

    private fun allDay(title: String, person: Person, recurring: Boolean = false) =
        EventUi(EventRef("sample", "family", title), title, "All day", "All day", listOf(person), allDay = true, recurring = recurring, startSort = 0)

    private val today = listOf(
        event("School run", "07:45–08:30", sam),
        event("Boiler service", "10:00–11:00", Person.Family),
        event("Plumber quote call", "13:00–13:30", Person.Family),
        event("Swimming", "16:00–17:00", mia, recurring = true),
        event("Dinner with Jo & Priya", "19:30–21:00", alex),
    )

    private val comingUp = listOf(
        DayUi(LocalDate.of(2026, 9, 24), listOf(event("Office day", "09:00–17:00", alex), event("Football", "18:00–19:00", mia))),
        DayUi(
            LocalDate.of(2026, 9, 25),
            listOf(allDay("Bin day", Person.Family, recurring = true), event("Dentist", "12:30–13:30", sam)),
        ),
        DayUi(
            LocalDate.of(2026, 9, 26),
            listOf(
                allDay("INSET day — no school", Person.Family),
                event("Piano", "15:30–16:30", mia, recurring = true),
                event("Book club", "20:00–22:00", sam),
            ),
        ),
    )

    private fun calendarHome(dark: Boolean) = ShellUiState(
        dark = dark,
        tabs = listOf(TabItem("calendar", "Calendar", "calendar_month")),
        homeCards = HomeCardPlacer.place(
            listOf(
                HomeCard("calendar.today", HomeCardSize.TALL, 100) { TodayCard(today, onAdd = {}) },
                HomeCard("calendar.comingUp", HomeCardSize.WIDE, 50) { ComingUpCard(comingUp) },
            ),
        ),
    )

    private val forecastDays = listOf(
        DailyWeather(at.toLocalDate(), Condition.PARTLY_CLOUDY, 19.0, 11.0, LocalTime.of(6, 50), LocalTime.of(19, 2)),
        DailyWeather(at.toLocalDate().plusDays(1), Condition.RAIN, 17.0, 10.0, LocalTime.of(6, 52), LocalTime.of(19, 0)),
        DailyWeather(at.toLocalDate().plusDays(2), Condition.CLEAR, 21.0, 12.0, LocalTime.of(6, 53), LocalTime.of(18, 58)),
    )

    /** The whole Home with Today, Coming up and the weather in the header (9 §4.2). */
    private fun weatherHome(dark: Boolean) = calendarHome(dark).copy(
        homeCards = HomeCardPlacer.place(
            listOf(
                HomeCard("calendar.today", HomeCardSize.TALL, 100) { TodayCard(today) },
                HomeCard("calendar.comingUp", HomeCardSize.WIDE, 50) { ComingUpCard(comingUp) },
            ),
        ),
        headerItems = listOf(
            HeaderItem("weather", 10) { WeatherHeaderItem(HeaderWeather.Now(Condition.PARTLY_CLOUDY, night = false, temperature = 17.0, high = 19.0, low = 11.0, days = forecastDays)) },
        ),
    )

    private val relax = LightScene("relax", "Relax")
    private val bright = LightScene("bright", "Bright")
    private val rooms = listOf(
        LightRoom("lounge", "Lounge", on = true, brightness = 70, scenes = listOf(relax, bright), activeSceneId = relax.id, dimmable = true),
        LightRoom("kitchen", "Kitchen", on = false, brightness = 70, scenes = listOf(relax, bright), activeSceneId = null, dimmable = true),
        LightRoom("hall", "Hall", on = true, brightness = 100, scenes = emptyList(), activeSceneId = null, dimmable = false),
        LightRoom("garden", "Garden", on = true, brightness = 30, scenes = emptyList(), activeSceneId = null, dimmable = true),
    )
    private val noHouse = HouseActions({}, {})

    private fun speakers(id: String, vararg names: String, state: PlayState, nowPlaying: NowPlaying?, volume: Int) = SpeakerGroup(
        id, names.map { SpeakerRoom("$it-id", it, volume) }, "${names.first()}-id", state, nowPlaying,
        artUrl = nowPlaying?.let { "art" }, canSkip = nowPlaying !is NowPlaying.Radio, volume = volume, startedAtMillis = null,
    )

    private val groups = listOf(
        speakers("l", "Lounge", "Dining room", state = PlayState.PLAYING, nowPlaying = NowPlaying.Radio("Culvery FM", "The Breakfast Show"), volume = 40),
        speakers("k", "Kitchen", state = PlayState.PAUSED, nowPlaying = NowPlaying.Track("Song", "Artist", "Album"), volume = 30),
        speakers("b", "Bedroom", state = PlayState.STOPPED, nowPlaying = null, volume = 30),
    )

    // In capability order, as the rail lists them once each is set up.
    private val allTabs = listOf(
        TabItem("calendar", "Calendar", Icons.CALENDAR_MONTH),
        TabItem("music", "Music", Icons.SPEAKER),
        TabItem("lights", "Lights", Icons.LIGHTBULB),
        TabItem("door", "Door", Icons.DOORBELL),
    )

    /**
     * Every card wanting to show, at the capabilities' sizes and priorities: Lights (35) above Music (30) on the right.
     * Coming up is always offered, so the placer is what leaves it out beside a REGULAR card.
     */
    private fun homeCardList(lights: Boolean = true, music: Boolean = true) = listOfNotNull(
        HomeCard("calendar.today", HomeCardSize.TALL, 100) { TodayCard(today) },
        HomeCard("calendar.comingUp", HomeCardSize.WIDE, 50) { ComingUpCard(comingUp) },
        HomeCard("lights.card", HomeCardSize.REGULAR, 35) {
            LightsCard(rooms[0], allOffLit = true, status = null, line = null, MainRoomActions({}, {}, {}), {})
        }.takeIf { lights },
        HomeCard("music.card", HomeCardSize.REGULAR, 30) {
            MusicCard(HomePick(groups[0], nothingPlaying = false), null, null, GroupActions.None)
        }.takeIf { music },
    )

    private fun homeCards(music: Boolean = true) = HomeCardPlacer.place(homeCardList(music = music))

    /**
     * Today with a utility card on top and Lights and Music in a row beneath (10 §4.9); the card is a tagged placeholder
     * until the Shopping card is wired in.
     */
    private fun shoppingHome(dark: Boolean, lights: Boolean = true, music: Boolean = true) = calendarHome(dark).copy(
        tabs = allTabs,
        homeCards = HomeCardPlacer.place(
            homeCardList(lights, music) +
                HomeCard("shopping.placeholder", HomeCardSize.UTILITY, 40) {
                    HhCard(Modifier.fillMaxSize()) { Text("Shopping", style = HhType.cardTitle, color = Culvery.colors.ink) }
                },
        ),
    )

    /** One tagged tray row at a Hoover row's height, standing in for the capability's (11 §4.4). */
    private val trayRow = TrayButton("tray.row", 20) {
        HhCard(Modifier.fillMaxWidth().height(68.dp)) { Text("Tray row", style = HhType.cardTitle, color = Culvery.colors.ink) }
    }

    /** A tile's place in the tray: the modes' two above the hoover's row, the sounds' three below it (18 §4.1). */
    private fun trayMode(id: String, order: Int, label: String, width: TrayWidth = TrayWidth.HALF) = TrayButton(id, order, width) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(17.dp)).background(Culvery.colors.surf2).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val style = if (width == TrayWidth.THIRD) HhType.buttonLabel.copy(fontSize = 13.sp) else HhType.cardTitle
            Text(label, style = style, color = Culvery.colors.ink, maxLines = 1)
        }
    }

    private val trayModes = listOf(
        trayMode("holiday.mode", 10, "Holiday"),
        trayMode("mode.party", 11, "Party"),
        trayMode("mode.modea", 12, "Film night"),
        trayMode("mode.modeb", 13, "Bedtime"),
    )

    private val trayPads = listOf(
        trayMode("pad.1", 81, "Honk", TrayWidth.THIRD),
        trayMode("pad.2", 82, "Howl", TrayWidth.THIRD),
        trayMode("pad.3", 83, "Bell", TrayWidth.THIRD),
    )

    /** The pads before the gate's first read: faded, with no line. */
    private val trayPadsUnread = (1..3).map { n ->
        TrayButton("pad.$n", 80 + n, TrayWidth.THIRD) {
            HouseModeThirdTile("pad$n", "Pad $n", "Play", enabled = true, onTap = {}, faded = true) {
                Text("$n", style = HhType.buttonLabel, color = Culvery.colors.accent)
            }
        }
    }

    /** Taekwondo's third right of the pads (18 Ruling 3), which leaves room for two of them. */
    private val trayTaekwondo = trayMode("taekwondo", 90, "Taekwondo", TrayWidth.THIRD)

    private fun trayHome(
        dark: Boolean, shopping: Boolean, lights: Boolean = true, music: Boolean = true, modes: Int = TRAY_MODES, pads: Int = 0, taekwondo: Boolean = false,
        unread: Boolean = false,
    ): ShellUiState {
        require(modes <= TRAY_MODES) { "The tray's first row holds $TRAY_MODES modes, not $modes" }
        return calendarHome(dark).copy(
            tabs = allTabs,
            homeCards = HomeCardPlacer.place(
                homeCardList(lights, music) +
                    listOfNotNull(
                        HomeCard("shopping.placeholder", HomeCardSize.UTILITY, 40) {
                            HhCard(Modifier.fillMaxSize()) { Text("Shopping", style = HhType.cardTitle, color = Culvery.colors.ink) }
                        }.takeIf { shopping },
                    ),
                listOf(trayRow) + trayModes.take(modes) + (if (unread) trayPadsUnread else trayPads).take(pads) + listOfNotNull(trayTaekwondo.takeIf { taekwondo }),
            ),
        )
    }

    /**
     * The Shopping capability's own card, over the sample provider and an in-memory list of Milk, Bread and Eggs, in the
     * utility slot with Lights and Music beneath (10 §4.9). Nothing reads the list: the checks never run, so the card
     * shows what was stored.
     */
    private fun realShoppingCard(): HomeCard {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ShoppingDatabase::class.java).allowMainThreadQueries().build()
        shoppingDb = db
        val wall = WallClock { System.currentTimeMillis() }
        val provider = SampleShoppingProvider(clock = wall)
        val store = ShoppingStore(db)
        val learning = ShoppingLearning(store, wall)
        val lock = ShoppingLock()
        val sync = ShoppingSync(store, setOf(provider), learning, lock, wall)
        val loop = ShoppingDrainLoop(sync, wall, shoppingScope)
        val toaster = object : Toaster {
            override fun show(message: String, icon: String, urgent: Boolean, action: ToastAction?) = Unit
        }
        val host = object : AlertHost {
            override val inFront = MutableStateFlow(false)
            override val lowered = MutableStateFlow(false)
            override val showing = MutableStateFlow(false)

            private val handle = object : AlertHandle {
                override val showing = MutableStateFlow(false)

                override fun dismiss() = Unit
            }

            override fun show(loud: Boolean, holdsAwake: Boolean, content: @Composable () -> Unit) = handle

            override fun showIfFree(holdsAwake: Boolean, content: @Composable () -> Unit): AlertHandle? = handle

            override suspend fun quieted() = Unit

            override fun wake() = Unit

            override suspend fun duck(forMillis: Long) = Unit
        }
        val recipes = RecipeStore(db)
        val photoFiles = RecipePhotoFiles(context)
        val intake = RecipeIntake(store, recipes, photoFiles, setOf(provider), emptySet(), lock, wall)
        val checks = ShoppingChecks(store, sync, intake, object : ScreenLit {
            override val lit = MutableStateFlow(false)
        }, shoppingScope)
        val actions = ShoppingActions(store, learning, lock, loop, checks, toaster, wall, shoppingScope)
        val access = NoAccess()
        val view = ShoppingView(store, actions, setOf(provider), shoppingScope)
        val capability = ShoppingCapability(
            store = store,
            providers = setOf(provider),
            view = view,
            actions = actions,
            learning = learning,
            checks = checks,
            focus = ShoppingFocus(),
            connections = ShoppingConnections(store, setOf(provider), setOf(provider), recipes, RecipeFiles({ null }, Dispatchers.Unconfined), photoFiles, sync, lock, loop, learning, access, toaster, shoppingScope),
            recipes = RecipesView(recipes, intake, view, photoFiles, lock, wall),
            intake = intake,
            toaster = toaster,
            clock = HouseholdClock(MutableStateFlow(ZoneOffset.UTC), wall, shoppingScope, ticks = emptyFlow()),
        )
        runBlocking {
            store.connect(Connection("c1", SAMPLE_DESCRIPTOR.id, "the sample list", emptyMap()))
            store.saveRead(
                listOf("Milk", "Bread", "Eggs").mapIndexed { i, text -> ShoppingItem("g$i", text, Instant.EPOCH) },
                ShoppingHealth.OK,
                wall.nowMillis(),
            )
        }
        return runBlocking { capability.cards().first().single() }
    }

    private fun realShoppingHome(dark: Boolean) = calendarHome(dark).copy(
        tabs = allTabs.toMutableList().apply { add(1, TabItem("shopping", "Shopping", Icons.SHOPPING_CART)) },
        homeCards = HomeCardPlacer.place(homeCardList() + realShoppingCard()),
    )

    private fun fullHome(dark: Boolean) = weatherHome(dark).copy(tabs = allTabs, homeCards = homeCards())

    private fun lightsHome(dark: Boolean, music: Boolean) = calendarHome(dark).copy(tabs = allTabs, homeCards = homeCards(music))

    private fun snap(
        name: String,
        dark: Boolean,
        state: ShellUiState = ShellUiState(dark = dark),
        fontScale: Float = 1f,
        watching: Boolean = false,
        seasonal: SeasonalTheme? = null,
        birthday: Birthday? = null,
        ready: () -> Unit = {},
        tabContent: @Composable (String) -> Unit = {},
        overlay: @Composable () -> Unit = {},
    ) {
        val grey = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }.asImageBitmap()
        compose.setContent {
            CompositionLocalProvider(LocalShellNavigator provides RecordingNavigator(), LocalArtSource provides ArtSource { grey }) {
                CulveryTheme(dark = dark, seasonal = seasonal, birthday = birthday) {
                    WithFontScale(fontScale) {
                        Box(Modifier.fillMaxSize()) {
                            CulveryShell(
                                state = state,
                                now = { at },
                                onSelectTab = {},
                                onOpenSettings = {},
                                onSignOut = {},
                                onToggleThemePreview = {},
                                watching = watching,
                                tabContent = tabContent,
                            )
                            overlay()
                        }
                    }
                }
            }
        }
        ready()
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test
    fun homeEmptyDark() = snap("home_empty_dark", dark = true)

    @Test
    fun homeEmptyLight() = snap("home_empty_light", dark = false)

    @Test
    fun homeWithSessionDark() = snap(
        "home_session_dark",
        dark = true,
        state = ShellUiState(dark = true, session = SessionUi("Alex", "Admin")),
    )

    /** The camera running: the pill sits left of the signed-in block (9 §6.7). */
    @Test
    fun homeWatchingDark() = snap(
        "home_watching_dark", dark = true, watching = true,
        state = ShellUiState(dark = true, session = SessionUi("Alex", "Admin")),
    )

    @Test
    fun homeWatchingLight() = snap(
        "home_watching_light", dark = false, watching = true,
        state = ShellUiState(dark = false, session = SessionUi("Alex", "Admin")),
    )

    /** Previewing the day theme by day's end: the control reads "Day · Preview" (9 §4.1). */
    @Test
    fun homePreviewLight() = snap(
        "home_preview_light", dark = false,
        state = ShellUiState(dark = false, previewing = true, session = SessionUi("Alex", "Admin")),
    )

    @Test
    fun toastDark() {
        // The toast hides itself after 3.5 s; hold the clock so it is still there for the capture.
        compose.mainClock.autoAdvance = false
        snap("home_toast_dark", dark = true) {
            ToastLayer(ToastMessage(1, "Mia can only change events they created.", "info"), FakeUserActivity()) {}
        }
    }

    /** A warning with [left] ms of its 20 s to go, on a clock that holds still so the capture shows exactly that. */
    private fun warningSnap(name: String, text: String, tag: String, left: Long) {
        compose.mainClock.autoAdvance = false
        snap(name, dark = true) { ClosingWarningLayer(text, tag, endsAt = 100_000L + left, nowMillis = { 100_000L }) }
    }

    @Test
    fun settingsWarningDark() = warningSnap("settings_warning_dark", SETTINGS_CLOSING, "settings_warning", CLOSING_WARNING_MS)

    @Test
    fun settingsWarningHalfDark() = warningSnap("settings_warning_half_dark", SETTINGS_CLOSING, "settings_warning", CLOSING_WARNING_MS / 2)

    @Test
    fun sheetWarningDark() = warningSnap("sheet_warning_dark", SHEET_CLOSING, "sheet_warning", CLOSING_WARNING_MS)

    /** The wide card alone on the right, with neither Lights nor Music (9 §6.1). */
    @Test
    fun homeComingUpDark() = snap("home_coming_up_dark", dark = true, state = calendarHome(dark = true))

    /** One REGULAR card takes the whole right column (9 §6.1). */
    @Test
    fun homeLightsOnlyDark() = snap("home_lights_only_dark", dark = true, state = lightsHome(dark = true, music = false))

    /** Lights above Music, Coming up gone (9 §6.1). */
    @Test
    fun homeLightsMusicDark() = snap("home_lights_music_dark", dark = true, state = lightsHome(dark = true, music = true))

    @Test
    fun homeWithCalendarLight() = snap("home_calendar_light", dark = false, state = calendarHome(dark = false))

    @Test
    fun homeRailBadgeDark() = snap(
        "home_rail_badge_dark", dark = true,
        state = calendarHome(dark = true).copy(tabs = listOf(TabItem("calendar", "Calendar", "calendar_month", RailBadge.Count(2, "2 unseen rings")))),
    )

    @Test
    fun homeWithWeatherDark() = snap("home_weather_dark", dark = true, state = weatherHome(dark = true))

    @Test
    fun homeWithWeatherLight() = snap("home_weather_light", dark = false, state = weatherHome(dark = false))

    @Test
    fun pinPadDark() = snap("pin_pad_dark", dark = true) {
        PinPadSheet("Change settings", PinReason.Generic, error = null, lockedUntilMillis = null, onSubmit = {}, onCancel = {})
    }

    @Test
    fun pinPadDetail() = snap("pin_pad_detail", dark = true) {
        PinPadSheet(
            "Trust this Home Assistant",
            PinReason.Generic,
            error = null,
            lockedUntilMillis = null,
            onSubmit = {},
            onCancel = {},
            detail = "Certificate fingerprint\n0001 0203 0405 0607 0809 0a0b 0c0d 0e0f 1011 1213 1415 1617 1819 1a1b 1c1d 1e1f",
        )
    }

    @Test
    fun pinPadLight() = snap("pin_pad_light", dark = false) {
        PinPadSheet("Change settings", PinReason.Generic, error = null, lockedUntilMillis = null, onSubmit = {}, onCancel = {})
    }

    @Test
    fun pinPadWrongDark() = snap("pin_pad_wrong_dark", dark = true) {
        PinPadSheet("Change settings", PinReason.Generic, error = PinError.WrongPin, lockedUntilMillis = null, onSubmit = {}, onCancel = {})
    }

    @Test
    fun homeFontScale15() = snap("home_fs15", dark = false, state = weatherHome(dark = false), fontScale = 1.5f)

    @Test
    fun pinPadFontScale15() = snap("pin_pad_fs15", dark = false, fontScale = 1.5f) {
        PinPadSheet("Change settings", PinReason.Generic, error = PinError.WrongPin, lockedUntilMillis = null, onSubmit = {}, onCancel = {})
    }

    @Test
    fun homeFullDark() = snap("home_full_dark", dark = true, state = fullHome(dark = true))

    @Test
    fun homeFullLight() = snap("home_full_light", dark = false, state = fullHome(dark = false))

    @Test
    fun homeHalloweenDark() = snap("home_halloween_dark", dark = true, state = fullHome(dark = true), seasonal = SeasonalTheme.HALLOWEEN)

    @Test
    fun homeHalloweenLight() = snap("home_halloween_light", dark = false, state = fullHome(dark = false), seasonal = SeasonalTheme.HALLOWEEN)

    @Test
    fun homeChristmasDark() = snap("home_christmas_dark", dark = true, state = fullHome(dark = true), seasonal = SeasonalTheme.CHRISTMAS)

    @Test
    fun homeChristmasLight() = snap("home_christmas_light", dark = false, state = fullHome(dark = false), seasonal = SeasonalTheme.CHRISTMAS)

    @Test
    fun homeBirthdayPinkDark() = snap("home_birthday_pink_dark", dark = true, state = fullHome(dark = true), birthday = pinkBirthday)

    @Test
    fun homeBirthdayPinkLight() = snap("home_birthday_pink_light", dark = false, state = fullHome(dark = false), birthday = pinkBirthday)

    @Test
    fun homeBirthdayTwoDark() = snap("home_birthday_two_dark", dark = true, state = fullHome(dark = true), birthday = Birthday(PersonPalette.colors[2], listOf("Sam", "Alex")))

    /** A second into a burst; the clock is held so the pieces stand where that second puts them. */
    @Test
    fun homeBirthdayConfettiDark() {
        compose.mainClock.autoAdvance = false
        snap(
            "home_birthday_confetti_dark", dark = true, state = fullHome(dark = true), birthday = pinkBirthday,
            ready = { compose.mainClock.advanceTimeBy(1_000) },
            overlay = { ConfettiBurst(seed = 11L, onDone = {}, Modifier.fillMaxSize()) },
        )
    }

    private val pinkBirthday = Birthday(PersonPalette.colors[2], listOf("Sam"))

    @Test
    fun doorCardOverHomeDark() = snap("home_door_card_dark", dark = true, state = fullHome(dark = true)) {
        AlertLayer({ DoorCard(DoorCardUi(unrecognised = false, device = "Front Door", time = "11:54", snapshot = null), onGotIt = {}, lowered = true) }, hidden = false)
    }

    @Test
    fun pinPadLockedDark() {
        // The countdown ticks each second; hold the clock so it still reads its first value.
        compose.mainClock.autoAdvance = false
        snap("pin_pad_locked_dark", dark = true) {
            PinPadSheet(
                "Change settings", PinReason.Generic, error = PinError.WrongPin, lockedUntilMillis = 30_000L,
                onSubmit = {}, onCancel = {}, nowMillis = { 0L },
            )
        }
    }

    @Test
    fun pinPadLockedLight() {
        // The countdown ticks each second; hold the clock so it still reads its first value.
        compose.mainClock.autoAdvance = false
        snap("pin_pad_locked_light", dark = false) {
            PinPadSheet(
                "Change settings", PinReason.Generic, error = PinError.WrongPin, lockedUntilMillis = 30_000L,
                onSubmit = {}, onCancel = {}, nowMillis = { 0L },
            )
        }
    }

    @Test
    fun musicTabLight() = snap(
        "tab_music_light", dark = false, state = fullHome(dark = false).copy(selectedTabId = "music"),
        tabContent = { MusicTab(groups, null, emptyMap(), emptySet(), {}, GroupActions.None) },
    )

    @Test
    fun lightsTabLight() = snap(
        "tab_lights_light", dark = false, state = fullHome(dark = false).copy(selectedTabId = "lights"),
        tabContent = { LightsTab(rooms, false, allOffLit = true, null, null, null, emptyMap(), null, {}, noHouse, RoomActions.None) },
    )

    /** Shopping above Lights and Music side by side; Coming up gone (10 §4.9). */
    @Test
    fun homeShoppingDark() = snap("home_shopping_dark", dark = true, state = shoppingHome(dark = true))

    @Test
    fun homeShoppingLight() = snap("home_shopping_light", dark = false, state = shoppingHome(dark = false))

    /** The One-tap tray beside Shopping, and at the row's left without it (11 §4.4). */
    @Test
    fun homeTrayShoppingDark() = snap("home_tray_shopping_dark", dark = true, state = trayHome(dark = true, shopping = true))

    @Test
    fun homeTrayShoppingLight() = snap("home_tray_shopping_light", dark = false, state = trayHome(dark = false, shopping = true))

    @Test
    fun homeTrayNoShoppingDark() = snap("home_tray_no_shopping_dark", dark = true, state = trayHome(dark = true, shopping = false))

    @Test
    fun homeTrayNoShoppingLight() = snap("home_tray_no_shopping_light", dark = false, state = trayHome(dark = false, shopping = false))

    @Test
    fun homeTrayAloneDark() = snap("home_tray_alone_dark", dark = true, state = trayHome(dark = true, shopping = false, lights = false, music = false))

    @Test
    fun homeTrayAloneLight() = snap("home_tray_alone_light", dark = false, state = trayHome(dark = false, shopping = false, lights = false, music = false))

    /** One mode, and a full tray: two modes, the hoover's row and three sounds (18 §4.1). */
    @Test
    fun homeTrayOneModeDark() = snap("home_tray_one_mode_dark", dark = true, state = trayHome(dark = true, shopping = true, modes = 1))

    @Test
    fun homeTrayOneModeLight() = snap("home_tray_one_mode_light", dark = false, state = trayHome(dark = false, shopping = true, modes = 1))

    @Test
    fun homeTrayFullDark() = snap("home_tray_full_dark", dark = true, state = trayHome(dark = true, shopping = true, modes = 2, pads = 3))

    @Test
    fun homeTrayFullLight() = snap("home_tray_full_light", dark = false, state = trayHome(dark = false, shopping = true, modes = 2, pads = 3))

    /** Fails if the fixture takes more modes than the tray's first row draws, so a snap would cut them without saying. */
    @Test
    fun theTrayFixtureRefusesMoreModesThanFit() {
        assertThrows(IllegalArgumentException::class.java) { trayHome(dark = true, shopping = true, modes = TRAY_MODES + 1) }
    }

    /** The pads before the gate's first read (two modes: a tray holds no more with pads). */
    @Test
    fun homeTrayPadsUnread() = snap("home_tray_pads_unread", dark = true, state = trayHome(dark = true, shopping = true, modes = 2, pads = 3, unread = true))

    /** Two pads and Taekwondo's third under the hoover's row (18 §4.1). */
    @Test
    fun homeTrayTaekwondoDark() = snap("home_tray_taekwondo_dark", dark = true, state = trayHome(dark = true, shopping = true, pads = 2, taekwondo = true))

    @Test
    fun homeTrayTaekwondoLight() = snap("home_tray_taekwondo_light", dark = false, state = trayHome(dark = false, shopping = true, pads = 2, taekwondo = true))

    /** The capability's own card: Milk, Bread and Eggs over the sample provider (10 §4.9). */
    @Test
    fun homeShoppingCardDark() = snap("home_shopping_card_dark", dark = true, state = realShoppingHome(dark = true), ready = ::awaitShoppingCard)

    @Test
    fun homeShoppingCardLight() = snap("home_shopping_card_light", dark = false, state = realShoppingHome(dark = false), ready = ::awaitShoppingCard)

    private fun awaitShoppingCard() = compose.waitUntil(5_000) {
        compose.waitForIdle()
        compose.onAllNodes(hasText("3 items")).fetchSemanticsNodes().isNotEmpty()
    }

    /** Without Lights, Music takes the row's whole width. */
    @Test
    fun homeShoppingNoLightsDark() = snap("home_shopping_no_lights_dark", dark = true, state = shoppingHome(dark = true, lights = false))

    @Test
    fun homeShoppingNoLightsLight() = snap("home_shopping_no_lights_light", dark = false, state = shoppingHome(dark = false, lights = false))

    /** Without Music, Lights takes the row's whole width. */
    @Test
    fun homeShoppingLightsOnlyDark() = snap("home_shopping_lights_only_dark", dark = true, state = shoppingHome(dark = true, music = false))

    @Test
    fun homeShoppingLightsOnlyLight() = snap("home_shopping_lights_only_light", dark = false, state = shoppingHome(dark = false, music = false))

    /** Shopping fills the right column when neither Lights nor Music shows. */
    @Test
    fun homeShoppingAloneDark() = snap("home_shopping_alone_dark", dark = true, state = shoppingHome(dark = true, lights = false, music = false))

    @Test
    fun homeShoppingAloneLight() = snap("home_shopping_alone_light", dark = false, state = shoppingHome(dark = false, lights = false, music = false))
}

/** Access for a scene that never asks for a PIN: every request is cancelled. */
private class NoAccess : AccessControl {
    override val session: StateFlow<Identified?> = MutableStateFlow(null)
    override val expiresAt: StateFlow<Long?> = MutableStateFlow(null)

    override suspend fun authorise(
        vararg anyOf: String,
        reason: PinReason,
        allow: (Identified, Set<String>) -> Boolean,
        refusal: Refusal,
        label: String?,
        detail: String?,
    ): Authorised? = null

    override fun beginSetupSession(person: Identified) = Unit

    override fun endSetupSession() = Unit

    override fun touch(holdForEdits: Boolean) = Unit

    override fun checkExpiry() = Unit

    override fun lock() = Unit
}
