package app.nimbule

import app.nimbule.data.ContextualCopy
import app.nimbule.data.NowMoment
import app.nimbule.data.NowMomentPicker
import app.nimbule.data.AudioDeviceReader
import app.nimbule.data.ConnectedAudioDevice
import app.nimbule.data.CalendarGlanceMapper
import app.nimbule.data.CalendarItem
import app.nimbule.data.ClockFormatter
import app.nimbule.data.GlancePage
import app.nimbule.data.GlancePageAssembler
import app.nimbule.data.GlancePageKind
import app.nimbule.data.GlancePageRanker
import app.nimbule.data.GlanceCarouselPolicy
import app.nimbule.data.GlanceSourceState
import app.nimbule.data.DismissedCardLedger
import app.nimbule.data.NotificationSnapshotStatus
import app.nimbule.data.canClaimCaughtUp
import app.nimbule.data.notificationGlanceState
import app.nimbule.data.shouldCommitNotificationSnapshot
import app.nimbule.data.GreetingFormatter
import app.nimbule.data.MusicFormatter
import app.nimbule.data.MusicIdleCopy
import app.nimbule.data.MusicNowPlaying
import app.nimbule.data.MusicSessionReader
import app.nimbule.data.identity
import app.nimbule.data.Bus165Schedule
import app.nimbule.data.BusPlace
import app.nimbule.data.BusPlaces
import app.nimbule.data.MetroAqua
import app.nimbule.data.MoovitLine
import app.nimbule.data.NimbuleTime
import app.nimbule.ui.DayPart
import app.nimbule.ui.DayPartResolver
import app.nimbule.ui.NimbuleMood
import app.nimbule.ui.NimbuleWallpaper
import app.nimbule.ui.WallpaperFamily
import app.nimbule.ui.WallpaperRecipe
import app.nimbule.ui.WallpaperTone
import app.nimbule.widgets.AnalogScallopClockRenderer
import app.nimbule.data.OpenMeteoParser
import app.nimbule.data.WeatherFormatter
import app.nimbule.widgets.UnlockDebounce
import app.nimbule.widgets.PolaroidFastPush
import app.nimbule.data.WeatherSnapshot
import app.nimbule.data.WhatsAppPreview
import app.nimbule.data.WhatsAppPreviewParser
import app.nimbule.data.WhatsAppMessageLine
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import android.media.session.PlaybackState
import java.util.Calendar
import java.util.TimeZone

class GreetingFormatterTest {
    @Test
    fun morningAfternoonEveningNight() {
        assertThat(GreetingFormatter.timeOfDayLabel(8)).isEqualTo("morning")
        assertThat(GreetingFormatter.timeOfDayLabel(14)).isEqualTo("afternoon")
        assertThat(GreetingFormatter.timeOfDayLabel(19)).isEqualTo("evening")
        assertThat(GreetingFormatter.timeOfDayLabel(23)).isEqualTo("night")
    }

    @Test
    fun greetingUsesName() {
        assertThat(GreetingFormatter.greeting("Priyanshu", 14))
            .isEqualTo("Good afternoon, Priyanshu")
    }

    @Test
    fun momentGreetingDropsName() {
        assertThat(GreetingFormatter.momentGreeting(19)).isEqualTo("Good evening")
    }

    @Test
    fun emptyNameFallsBack() {
        assertThat(GreetingFormatter.greeting("  ", 9)).isEqualTo("Good morning, there")
    }

    @Test
    fun subtitleForEvents() {
        assertThat(GreetingFormatter.momentSubtitle(0, 19)).isEqualTo("You're all caught up")
        assertThat(GreetingFormatter.momentSubtitle(1, 8)).isEqualTo("1 thing today")
        assertThat(GreetingFormatter.momentSubtitle(1, 19)).isEqualTo("1 thing left today")
        assertThat(GreetingFormatter.momentSubtitle(3, 8)).isEqualTo("3 things today")
        val next = CalendarItem("Networks", 1_700_000_000_000L, false, false)
        assertThat(
            GreetingFormatter.momentSubtitle(2, 14, nextTimed = next, nowEpochMs = 1_699_999_000_000L),
        ).startsWith("Next: Networks ·")
    }
}

class MusicIdleCopyTest {
    @Test
    fun greetingThenWeatherWhenCalendarEmpty() {
        val copy = MusicIdleCopy.from(
            hour24 = 15,
            items = emptyList(),
            weather = WeatherSnapshot(29.0, 3, 0L),
            nowEpochMs = 1_705_320_000_000L,
        )
        assertThat(copy.title).isEqualTo("Good afternoon")
        assertThat(copy.subtitle).isEqualTo("29° · cloudy")
    }

    @Test
    fun nextEventBeatsWeather() {
        val now = 1_705_320_000_000L
        val copy = MusicIdleCopy.from(
            hour24 = 15,
            items = listOf(CalendarItem("Gym", now + 3_600_000L, false, false)),
            weather = WeatherSnapshot(29.0, 0, 0L),
            nowEpochMs = now,
        )
        assertThat(copy.title).isEqualTo("Good afternoon")
        assertThat(copy.subtitle).startsWith("Next: Gym ·")
    }

    @Test
    fun holidayAloneUsesWeatherNotACount() {
        val now = 1_705_320_000_000L
        val holiday = CalendarItem(
            title = "Raksha Bandhan",
            beginEpochMs = now,
            allDay = true,
            isBirthday = false,
            isHoliday = true,
        )
        val copy = MusicIdleCopy.from(
            hour24 = 15,
            items = listOf(holiday),
            weather = WeatherSnapshot(29.0, 3, 0L),
            nowEpochMs = now,
        )
        assertThat(copy.subtitle).isEqualTo("29° · cloudy")
    }

    @Test
    fun caughtUpWhenNoCalendarAndNoWeather() {
        val copy = MusicIdleCopy.from(22, emptyList(), null, 0L)
        assertThat(copy.title).isEqualTo("Good night")
        assertThat(copy.subtitle).isEqualTo("You're all caught up")
    }
}

class ConnectedAudioDeviceTest {
    @Test
    fun batteryLabelWhenKnown() {
        assertThat(ConnectedAudioDevice("HUAWEI FreeBuds 5i", "Connected", 86).batteryLabel())
            .isEqualTo("86%")
    }

    @Test
    fun batteryLabelMissingOrOutOfRange() {
        assertThat(ConnectedAudioDevice("buds", "Connected", null).batteryLabel()).isNull()
        assertThat(ConnectedAudioDevice("buds", "Connected", -1).batteryLabel()).isNull()
        assertThat(ConnectedAudioDevice("buds", "Connected", 101).batteryLabel()).isNull()
    }

    @Test
    fun boxedIntegerFromReflectionIsAPercent() {
        val boxed: Any = java.lang.Integer.valueOf(86)
        assertThat(AudioDeviceReader.parseBatteryPercent(boxed)).isEqualTo(86)
        assertThat(AudioDeviceReader.parseBatteryPercent(-1)).isNull()
        assertThat(AudioDeviceReader.parseBatteryPercent("74")).isEqualTo(74)
        assertThat(AudioDeviceReader.parseBatteryPercent(null)).isNull()
    }

    @Test
    fun settingsStyleUsesLowestLivePercent() {
        assertThat(AudioDeviceReader.settingsStylePercent(listOf(100, 86, null))).isEqualTo(86)
        assertThat(AudioDeviceReader.settingsStylePercent(listOf(-1, null))).isNull()
    }

    @Test
    fun detailLineIncludesPercent() {
        assertThat(ConnectedAudioDevice("buds", "Connected", 86).detailLine())
            .isEqualTo("Connected · 86%")
    }
}

class GlancePageRankerTest {
    @Test
    fun whatsappBeatsGreeting() {
        val pages = listOf(
            GlancePage(GlancePageKind.GREETING, "Good afternoon", "clear"),
            GlancePage(GlancePageKind.WHATSAPP, "Madhura", "hey"),
        )
        assertThat(GlancePageRanker.pickPrimary(pages).kind).isEqualTo(GlancePageKind.WHATSAPP)
    }

    @Test
    fun birthdayBeatsWeather() {
        val pages = listOf(
            GlancePage(GlancePageKind.WEATHER, "28°", "Rain later"),
            GlancePage(GlancePageKind.BIRTHDAY, "Madhura's birthday", "Today"),
        )
        assertThat(GlancePageRanker.pickPrimary(pages).kind).isEqualTo(GlancePageKind.BIRTHDAY)
    }

    @Test
    fun carouselOrdersHighestFirst() {
        val ordered = GlancePageRanker.orderedForCarousel(
            listOf(
                GlancePage(GlancePageKind.GREETING, "g", "s"),
                GlancePage(GlancePageKind.REMINDER, "r", "s"),
                GlancePage(GlancePageKind.WHATSAPP, "w", "s"),
            ),
        )
        assertThat(ordered.map { it.kind }).containsExactly(
            GlancePageKind.WHATSAPP,
            GlancePageKind.REMINDER,
            GlancePageKind.GREETING,
        ).inOrder()
    }
}

class WeatherFormatterTest {
    @Test
    fun roundsTempLabel() {
        assertThat(WeatherFormatter.tempLabel(28.4)).isEqualTo("28°")
        assertThat(WeatherFormatter.tempLabel(28.6)).isEqualTo("29°")
        assertThat(WeatherFormatter.tempCLabel(4.2)).isEqualTo("4°C")
    }

    @Test
    fun conditionLabels() {
        assertThat(WeatherFormatter.conditionLabel(0)).isEqualTo("Clear")
        assertThat(WeatherFormatter.conditionLabel(61)).isEqualTo("Rain")
        assertThat(WeatherFormatter.conditionLabel(95)).isEqualTo("Thunderstorm")
    }

    @Test
    fun subtitleCombines() {
        val snap = WeatherSnapshot(30.0, 0, 0L)
        assertThat(WeatherFormatter.subtitle(snap)).isEqualTo("Clear · 30°")
    }
}

class OpenMeteoParserTest {
    @Test
    fun parsesCurrentBlock() {
        val json = """
            {"latitude":12.97,"longitude":77.59,"current":{"time":"2026-08-27T15:00","interval":900,"temperature_2m":28.4,"weather_code":3}}
        """.trimIndent()
        val snap = OpenMeteoParser.parseCurrent(json, fetchedAtEpochMs = 42L)
        assertThat(snap).isNotNull()
        assertThat(snap!!.temperatureC).isEqualTo(28.4)
        assertThat(snap.weatherCode).isEqualTo(3)
        assertThat(snap.fetchedAtEpochMs).isEqualTo(42L)
    }

    @Test
    fun returnsNullWhenMissing() {
        assertThat(OpenMeteoParser.parseCurrent("""{"current":{}}""", 1L)).isNull()
    }
}

class WhatsAppPreviewParserTest {
    @Test
    fun recognizesPackages() {
        assertThat(WhatsAppPreviewParser.isWhatsAppPackage("com.whatsapp")).isTrue()
        assertThat(WhatsAppPreviewParser.isWhatsAppPackage("com.whatsapp.w4b")).isTrue()
        assertThat(WhatsAppPreviewParser.isWhatsAppPackage("com.telegram")).isFalse()
    }

    @Test
    fun parsesTitleAndBody() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "Madhura",
            text = "hey",
            bigText = null,
            postedAtEpochMs = 10L,
        )
        assertThat(preview!!.sender).isEqualTo("Madhura")
        assertThat(preview.body).isEqualTo("hey")
    }

    @Test
    fun prefersBigText() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "Ariv",
            text = "short",
            bigText = "longer message body",
            postedAtEpochMs = 1L,
        )
        assertThat(preview!!.body).isEqualTo("longer message body")
    }

    @Test
    fun ignoresOwnSentYouTitle() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "You",
            text = "Uhm nahi",
            bigText = null,
            postedAtEpochMs = 10L,
        )
        assertThat(preview).isNull()
    }

    @Test
    fun ignoresYouPrefixedBody() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "Madhura",
            text = "You: Uhm nahi",
            bigText = null,
            postedAtEpochMs = 10L,
        )
        assertThat(preview).isNull()
    }

    @Test
    fun keepsIncomingFromContact() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "Madhura",
            text = "Maybe trough text",
            bigText = null,
            postedAtEpochMs = 10L,
        )
        assertThat(preview!!.sender).isEqualTo("Madhura")
    }

    @Test
    fun ignoresWhatsAppInboxSummary() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "WhatsApp",
            text = "3 messages from 2 chats",
            bigText = null,
            postedAtEpochMs = 10L,
        )
        assertThat(preview).isNull()
    }

    @Test
    fun pickActivePreviewTakesNewest() {
        val a = WhatsAppPreview("Madhura", "hi", 100L)
        val b = WhatsAppPreview("Prajwal Kamble", "Hi", 200L)
        assertThat(
            listOf(a, b).maxByOrNull { it.postedAtEpochMs },
        ).isEqualTo(b)
    }

    @Test
    fun staleAfterMaxAge() {
        val preview = WhatsAppPreview(sender = "X", body = "y", postedAtEpochMs = 0L)
        assertThat(WhatsAppPreviewParser.isStale(preview, nowEpochMs = 7 * 60 * 60 * 1000L)).isTrue()
        assertThat(WhatsAppPreviewParser.isStale(preview, nowEpochMs = 60_000L)).isTrue()
        assertThat(WhatsAppPreviewParser.isStale(preview.copy(postedAtEpochMs = 6 * 60_000L), nowEpochMs = 0L)).isTrue()
    }

    @Test
    fun lastIncomingWinsWhenTitleIsYou() {
        val preview = WhatsAppPreviewParser.fromChatLines(
            title = "You",
            text = "Kitna timeeee",
            bigText = null,
            postedAtEpochMs = 400L,
            conversationTitle = "Aditya Gayal",
            lines = listOf(
                WhatsAppMessageLine("Aditya Gayal", "coming?", 100L),
                WhatsAppMessageLine("You", "on my way", 200L),
                WhatsAppMessageLine("Aditya Gayal", "where", 300L),
                WhatsAppMessageLine("You", "Kitna timeeee", 400L),
            ),
        )
        assertThat(preview!!.sender).isEqualTo("Aditya Gayal")
        assertThat(preview.body).isEqualTo("where")
    }

    @Test
    fun ignoresNewMessageCountInbox() {
        val preview = WhatsAppPreviewParser.fromNotification(
            title = "WhatsApp",
            text = "3 new messages",
            bigText = null,
            postedAtEpochMs = 10L,
        )
        assertThat(preview).isNull()
    }

    @Test
    fun pickPrefersRealBodyOverCount() {
        val count = WhatsAppPreview("Aditya Gayal", "3 new messages", 200L)
        val real = WhatsAppPreview("Aditya Gayal", "where", 150L)
        assertThat(WhatsAppPreviewParser.pickActivePreview(listOf(count, real))!!.body)
            .isEqualTo("where")
    }

    @Test
    fun conversationIdentityPreservesNamesakesAndCollapsesOnlySameConversation() {
        val a = WhatsAppPreview("Same name", "old", 100L, "com.whatsapp:shortcut:a", "a1")
        val aUpdated = a.copy(body = "new", postedAtEpochMs = 300L, stableIdentity = "a2")
        val b = WhatsAppPreview("Same name", "other chat", 200L, "com.whatsapp:shortcut:b", "b1")
        val result = WhatsAppPreviewParser.pickActivePreviews(listOf(a, aUpdated, b))
        assertThat(result).hasSize(2)
        assertThat(result.map { it.body }).containsExactly("new", "other chat").inOrder()
    }

    @Test
    fun notificationIdentityIsOpaqueStableAndChangesWithMessageRevision() {
        val first = WhatsAppPreviewParser.notificationCardIdentity("com.whatsapp", "opaque-key-a", 100L)
        val repeated = WhatsAppPreviewParser.notificationCardIdentity("com.whatsapp", "opaque-key-a", 100L)
        val update = WhatsAppPreviewParser.notificationCardIdentity("com.whatsapp", "opaque-key-a", 200L)
        val namesakeChat = WhatsAppPreviewParser.notificationCardIdentity("com.whatsapp", "opaque-key-b", 100L)
        val shortcutA = WhatsAppPreviewParser.notificationCardIdentity(
            "com.whatsapp", "opaque-key-a", 100L, shortcutId = "shortcut-chat-a",
        )
        val shortcutAReplacement = WhatsAppPreviewParser.notificationCardIdentity(
            "com.whatsapp", "opaque-key-other", 100L, shortcutId = "shortcut-chat-a",
        )
        assertThat(first.first).isEqualTo(repeated.first)
        assertThat(first.second).isEqualTo(repeated.second)
        assertThat(first.second).isNotEqualTo(update.second)
        assertThat(first.first).isNotEqualTo(namesakeChat.first)
        assertThat(shortcutA.first).isEqualTo(shortcutAReplacement.first)
        assertThat(first.first).doesNotContain("Same name")
    }
}

class GlanceSourceStateTest {
    @Test
    fun notificationSourceDistinguishesDisabledAccessPendingAndFreshEmpty() {
        val now = 10_000_000L
        assertThat(notificationGlanceState(false, true, NotificationSnapshotStatus.CONNECTED, true, now, 0, now))
            .isEqualTo(GlanceSourceState.DISABLED)
        assertThat(notificationGlanceState(true, false, NotificationSnapshotStatus.UNKNOWN, false, 0L, 0, now))
            .isEqualTo(GlanceSourceState.ACCESS_REQUIRED)
        assertThat(notificationGlanceState(true, true, NotificationSnapshotStatus.UNKNOWN, false, 0L, 0, now))
            .isEqualTo(GlanceSourceState.CONNECTING)
        assertThat(notificationGlanceState(true, true, NotificationSnapshotStatus.CONNECTED, true, now, 0, now))
            .isEqualTo(GlanceSourceState.FRESH_EMPTY)
    }

    @Test
    fun caughtUpRequiresFreshEmptyCalendarAndNotificationSources() {
        assertThat(canClaimCaughtUp(GlanceSourceState.FRESH_EMPTY, GlanceSourceState.FRESH_EMPTY)).isTrue()
        listOf(
            GlanceSourceState.ACCESS_REQUIRED,
            GlanceSourceState.CONNECTING,
            GlanceSourceState.DISCONNECTED,
            GlanceSourceState.FRESH_ITEMS,
            GlanceSourceState.STALE,
            GlanceSourceState.FAILED,
            GlanceSourceState.DISABLED,
        ).forEach { unavailable ->
            assertThat(canClaimCaughtUp(GlanceSourceState.FRESH_EMPTY, unavailable)).isFalse()
        }
    }

    @Test
    fun notificationSnapshotBecomesStaleWhenListenerProcessIsNotConnected() {
        val now = 20_000_000L
        assertThat(notificationGlanceState(true, true, NotificationSnapshotStatus.CONNECTED, false, now - 1_000L, 1, now))
            .isEqualTo(GlanceSourceState.DISCONNECTED)
    }

    @Test
    fun snapshotCommitRejectsDelayedOlderAndDisconnectedReads() {
        assertThat(shouldCommitNotificationSnapshot(true, 3, 3, 12, 12)).isTrue()
        assertThat(shouldCommitNotificationSnapshot(true, 3, 4, 12, 12)).isFalse()
        assertThat(shouldCommitNotificationSnapshot(true, 3, 3, 12, 13)).isFalse()
        assertThat(shouldCommitNotificationSnapshot(false, 3, 3, 12, 12)).isFalse()
    }
}

class DismissedCardLedgerTest {
    @Test
    fun dismissalsSurviveFilteringAndRepeatedRefreshes() {
        val now = 50_000L
        val one = DismissedCardLedger.dismiss(emptySet(), "message-one", now, 60_000L)
        val afterUnrelatedSnapshot = DismissedCardLedger.pruneExpired(one, now + 1_000L)
        assertThat(DismissedCardLedger.activeIds(afterUnrelatedSnapshot, now + 1_000L)).contains("message-one")
        val afterRepeatedRefresh = DismissedCardLedger.pruneExpired(afterUnrelatedSnapshot, now + 2_000L)
        assertThat(DismissedCardLedger.activeIds(afterRepeatedRefresh, now + 2_000L)).contains("message-one")
        assertThat(DismissedCardLedger.activeIds(afterRepeatedRefresh, now + 2_000L)).doesNotContain("message-two")
    }

    @Test
    fun newContentIdentityIsNotHiddenByOldDismissal() {
        val now = 100_000L
        val ledger = DismissedCardLedger.dismiss(emptySet(), "conversation-revision-1", now, 60_000L)
        assertThat(DismissedCardLedger.activeIds(ledger, now)).contains("conversation-revision-1")
        assertThat(DismissedCardLedger.activeIds(ledger, now)).doesNotContain("conversation-revision-2")
    }

    @Test
    fun expiredAndLegacyEntriesAreBoundedAndMigrated() {
        val now = 200_000L
        val migrated = DismissedCardLedger.pruneExpired(setOf("old-card"), now)
        assertThat(DismissedCardLedger.activeIds(migrated, now)).contains("old-card")
        assertThat(DismissedCardLedger.activeIds(migrated, now + 7L * 60 * 60_000L)).isEmpty()
        val expired = DismissedCardLedger.dismiss(emptySet(), "expired", now - 100L, 50L)
        assertThat(DismissedCardLedger.pruneExpired(expired, now)).isEmpty()
    }
}

class GlanceCarouselPolicyTest {
    @Test
    fun pinnedOrManuallySelectedSixthCardIsRetained() {
        val pages = (1..6).map {
            GlancePage(GlancePageKind.WHATSAPP, "Title $it", "Body", priority = 100 - it, id = "page-$it")
        }
        assertThat(GlanceCarouselPolicy.cards(pages, 5, pinnedPageId = "page-6").map { it.id })
            .contains("page-6")
        assertThat(GlanceCarouselPolicy.cards(pages, 5, selectedPageId = "page-6").map { it.id })
            .contains("page-6")
    }

    @Test
    fun urgentHoldWinsAndOnlyPublishesHeldCard() {
        val pages = listOf(
            GlancePage(GlancePageKind.GREETING, "Hello", "Day", priority = 12, id = "greeting"),
            GlancePage(GlancePageKind.MISSED_CALL, "Call", "Now", priority = 88, id = "call"),
        )
        assertThat(GlanceCarouselPolicy.cards(pages, 5, heldPageId = "call", pinnedPageId = "greeting").map { it.id })
            .containsExactly("call")
    }

    @Test
    fun priorityBelowHoldThresholdDoesNotHidePinnedCard() {
        val pages = listOf(
            GlancePage(GlancePageKind.MISSED_CALL, "Call", "Now", priority = 88, id = "call"),
            GlancePage(GlancePageKind.WHATSAPP, "Pinned", "Text", priority = 66, id = "pinned"),
        )
        val result = GlanceCarouselPolicy.cards(pages, 1, pinnedPageId = "pinned")
        assertThat(result.map { it.id }).containsExactly("pinned")
    }
}

class GlancePageAssemblerTest {
    @Test
    fun whatsappBecomesPrimary() {
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = 14,
            weather = WeatherSnapshot(28.0, 0, 1L),
            whatsapp = WhatsAppPreview("Madhura", "hey", 1L),
            nowEpochMs = 1L,
        )
        assertThat(GlancePageRanker.pickPrimary(pages).kind).isEqualTo(GlancePageKind.WHATSAPP)
        assertThat(GlancePageRanker.pickPrimary(pages).weatherTempLabel).isEqualTo("28°")
    }

    @Test
    fun noSourceDataUsesNeutralGreetingUnlessBothSourcesWereCheckedEmpty() {
        val unverified = GlancePageAssembler.assemble("", 18, null, null, 10L)
        assertThat(unverified.first { it.kind == GlancePageKind.GREETING }.subtitle)
            .isEqualTo("Your day at a glance")
        val verified = GlancePageAssembler.assemble(
            displayName = "", hour24 = 18, weather = null, whatsapp = null,
            nowEpochMs = 10L, canClaimCaughtUp = true,
        )
        assertThat(verified.first { it.kind == GlancePageKind.GREETING }.subtitle)
            .isEqualTo("You're all caught up")
    }

    @Test
    fun messageCardIdentityUsesOpaqueRevisionAndRetainsSourcePackage() {
        val first = WhatsAppPreview("Same name", "first", 1_000L, "com.whatsapp:shortcut:one", "revision-one", "com.whatsapp")
        val second = first.copy(body = "updated", postedAtEpochMs = 2_000L, stableIdentity = "revision-two")
        val firstPage = GlancePageAssembler.assemble("", 12, null, first, 2_000L).first { it.kind == GlancePageKind.WHATSAPP }
        val secondPage = GlancePageAssembler.assemble("", 12, null, second, 2_000L).first { it.kind == GlancePageKind.WHATSAPP }
        assertThat(firstPage.id).isNotEqualTo(secondPage.id)
        assertThat(firstPage.sourcePackage).isEqualTo("com.whatsapp")
    }

    @Test
    fun birthdayBeatsWeatherText() {
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = 10,
            weather = WeatherSnapshot(28.0, 0, 1L),
            whatsapp = null,
            nowEpochMs = 1_000L,
            calendarItems = listOf(
                CalendarItem("Madhura's birthday", beginEpochMs = 2_000L, allDay = true, isBirthday = true),
            ),
        )
        assertThat(GlancePageRanker.pickPrimary(pages).kind).isEqualTo(GlancePageKind.BIRTHDAY)
    }

    @Test
    fun freshWhatsAppBeatsTodaysHoliday() {
        val local = Calendar.getInstance()
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }
        val now = System.currentTimeMillis()
        val pages = GlancePageAssembler.assemble(
            displayName = "Priyanshu",
            hour24 = 16,
            weather = WeatherSnapshot(28.0, 0, now),
            whatsapp = WhatsAppPreview("Aditya Gayal", "where", now - 30_000L),
            nowEpochMs = now,
            calendarItems = listOf(
                CalendarItem(
                    title = "Raksha Bandhan",
                    beginEpochMs = utc.timeInMillis,
                    allDay = true,
                    isBirthday = false,
                    calendarName = "Holidays in India",
                    isHoliday = true,
                ),
            ),
        )
        val primary = GlancePageRanker.pickPrimary(pages)
        assertThat(primary.kind).isEqualTo(GlancePageKind.WHATSAPP)
        assertThat(primary.title).isEqualTo("Aditya Gayal")
    }
}

class CalendarGlanceMapperTest {
    @Test
    fun detectsBirthdayWords() {
        assertThat(CalendarGlanceMapper.detectBirthday("John Birthday")).isTrue()
        assertThat(CalendarGlanceMapper.detectBirthday("Standup")).isFalse()
    }

    @Test
    fun mapsReminderPage() {
        val pages = CalendarGlanceMapper.toPages(
            listOf(CalendarItem("Dentist", 3_600_000L, false, false)),
            nowEpochMs = 0L,
            weatherTempLabel = "28°",
        )
        assertThat(pages.single().kind).isEqualTo(GlancePageKind.REMINDER)
        assertThat(pages.single().subtitle).contains("Starts")
    }

    @Test
    fun holidaySubtitle() {
        val local = java.util.Calendar.getInstance()
        val utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(java.util.Calendar.YEAR), local.get(java.util.Calendar.MONTH), local.get(java.util.Calendar.DAY_OF_MONTH))
        }
        val todayItem = CalendarItem(
            title = "Something Today",
            beginEpochMs = utc.timeInMillis,
            allDay = true,
            isBirthday = false,
            calendarName = "Holidays in India",
            isHoliday = true,
        )
        assertThat(ContextualCopy.nextSubtitle(todayItem, System.currentTimeMillis()))
            .isEqualTo("Today · Holiday")

        utc.add(java.util.Calendar.DAY_OF_MONTH, 1)
        val tomorrowItem = todayItem.copy(title = "Raksha Bandhan", beginEpochMs = utc.timeInMillis)
        assertThat(CalendarGlanceMapper.whenLabel(tomorrowItem, System.currentTimeMillis()))
            .isEqualTo("Tomorrow")
        assertThat(ContextualCopy.nextSubtitle(tomorrowItem, System.currentTimeMillis()))
            .isEqualTo("Tomorrow · Holiday")
        assertThat(CalendarGlanceMapper.detectHoliday("Raksha Bandhan", "Holidays in India")).isTrue()
    }

    @Test
    fun soonTimedEventBeatsTomorrowHoliday() {
        val now = System.currentTimeMillis()
        val pages = listOf(
            GlancePage(
                GlancePageKind.REMINDER,
                "Raksha Bandhan",
                "Tomorrow · Holiday",
                priority = CalendarGlanceMapper.priorityFor(
                    CalendarItem("Raksha Bandhan", now + 36L * 60 * 60_000L, true, false, "Holidays", true),
                    now,
                ),
            ),
            GlancePage(
                GlancePageKind.REMINDER,
                "Dinner",
                "7:30 PM · Starts in 40 min",
                priority = 88,
            ),
        )
        assertThat(GlancePageRanker.pickPrimary(pages).title).isEqualTo("Dinner")
    }

    @Test
    fun nowMomentMusicBeatsMessage() {
        val track = MusicNowPlaying("Song", "Artist", "Spotube", true, 1L)
        val wa = WhatsAppPreview("Madhura", "hey", 1L)
        assertThat(
            NowMomentPicker.pick(track, wa, emptyList(), 1L, hour24 = 14),
        ).isInstanceOf(NowMoment.Music::class.java)
    }

    @Test
    fun skipMusicWhenDedicatedWidgetOnHome() {
        val track = MusicNowPlaying("Song", "Artist", "Spotube", true, 1L)
        val moment = NowMomentPicker.pick(track, null, emptyList(), 1L, hour24 = 14, skipMusic = true)
        assertThat(moment).isInstanceOf(NowMoment.Idle::class.java)
    }

    @Test
    fun pausedMusicDoesNotStealIdle() {
        val track = MusicNowPlaying("Song", "Artist", "Spotube", false, 1L)
        val moment = NowMomentPicker.pick(track, null, emptyList(), 1L, hour24 = 14)
        assertThat(moment).isInstanceOf(NowMoment.Idle::class.java)
    }

    @Test
    fun freshMessageBeatsIdle() {
        val wa = WhatsAppPreview("Madhura", "hey", 1_000L)
        val moment = NowMomentPicker.pick(null, wa, emptyList(), 1_000L + 60_000L, hour24 = 14)
        assertThat(moment).isInstanceOf(NowMoment.Message::class.java)
    }

    @Test
    fun friendlySpotubePackage() {
        assertThat(MusicFormatter.friendlyAppLabel("oss.krtirtho.spotube"))
            .isEqualTo("Spotube")
        assertThat(MusicFormatter.chipLabel(
            MusicNowPlaying("t", "a", "oss.krtirtho.spotube", true, 1L),
        )).isEqualTo("Spotube")
    }
}

class MusicFormatterTest {
    @Test
    fun playingAndPausedLines() {
        val playing = MusicNowPlaying("Cold", "NEFFEX", "Spotube", true, 1L)
        assertThat(MusicFormatter.line1(playing)).isEqualTo("Cold")
        assertThat(MusicFormatter.line2(playing)).isEqualTo("NEFFEX")
        val paused = playing.copy(isPlaying = false)
        assertThat(MusicFormatter.line2(paused)).startsWith("Paused")
    }

    @Test
    fun fromMetadataRequiresTitleOrArtist() {
        assertThat(
            MusicFormatter.fromMetadata(null, null, null, "App", true, 1L),
        ).isNull()
        val track = MusicFormatter.fromMetadata("Song", "Artist", null, "Spotube", true, 2L)
        assertThat(track!!.title).isEqualTo("Song")
        assertThat(track.artist).isEqualTo("Artist")
    }
}

class MusicSessionPlayingTest {
    @Test
    fun bufferingCountsAsPlaying() {
        assertThat(
            MusicSessionReader.isActivelyPlaying(PlaybackState.STATE_BUFFERING, 0f),
        ).isTrue()
    }

    @Test
    fun pausedIsNotPlayingUnlessSpeedPositive() {
        assertThat(
            MusicSessionReader.isActivelyPlaying(PlaybackState.STATE_PAUSED, 0f),
        ).isFalse()
        assertThat(
            MusicSessionReader.isActivelyPlaying(PlaybackState.STATE_PAUSED, 1f),
        ).isTrue()
    }

    @Test
    fun playingStateWins() {
        assertThat(
            MusicSessionReader.isActivelyPlaying(PlaybackState.STATE_PLAYING, 1f),
        ).isTrue()
    }

    @Test
    fun closedPlayerIsNotALiveSession() {
        assertThat(
            MusicSessionReader.isLiveSession(PlaybackState.STATE_PAUSED, 0f, hasMediaNotification = false),
        ).isFalse()
        assertThat(
            MusicSessionReader.isLiveSession(PlaybackState.STATE_STOPPED, 0f, hasMediaNotification = true),
        ).isFalse()
        assertThat(
            MusicSessionReader.isLiveSession(PlaybackState.STATE_PAUSED, 0f, hasMediaNotification = true),
        ).isTrue()
    }
}

class DayPartResolverTest {
    @Test
    fun morningAfternoonEveningNight() {
        assertThat(DayPartResolver.fromHour(8)).isEqualTo(DayPart.MORNING)
        assertThat(DayPartResolver.fromHour(11)).isEqualTo(DayPart.DAY)
        assertThat(DayPartResolver.fromHour(14)).isEqualTo(DayPart.DAY)
        assertThat(DayPartResolver.fromHour(15)).isEqualTo(DayPart.AFTERNOON)
        assertThat(DayPartResolver.fromHour(17)).isEqualTo(DayPart.EVENING)
        assertThat(DayPartResolver.fromHour(19)).isEqualTo(DayPart.SUNSET)
        assertThat(DayPartResolver.fromHour(23)).isEqualTo(DayPart.NIGHT)
        assertThat(DayPartResolver.fromHour(0)).isEqualTo(DayPart.NIGHT)
        assertThat(DayPartResolver.fromHour(3)).isEqualTo(DayPart.NIGHT)
    }

    @Test
    fun paleWallpaperGetsLightGlassAndDarkInk() {
        val snow = WallpaperTone.fromSample(0.81f, 0xFFCDCED3.toInt(), 0.04f)
        assertThat(snow.darkText).isTrue()
        assertThat(snow.ink).isEqualTo(0xFF202329.toInt())
        assertThat(WallpaperTone.luminance(snow.glass)).isGreaterThan(0.70f)
        assertThat(WallpaperTone.contrastRatio(snow.ink, snow.glass or 0xFF000000.toInt()))
            .isGreaterThan(4.5f)
    }

    @Test
    fun darkWallpaperGetsDarkGlassAndLightInk() {
        val night = WallpaperTone.fromSample(0.36f, 0xFF5D5D5F.toInt(), 0.04f)
        assertThat(night.darkText).isFalse()
        assertThat(WallpaperTone.luminance(night.glass)).isLessThan(0.25f)
    }

    @Test
    fun familyIgnoresTimeOfDay() {
        val eveningSnow = WallpaperTone.fromSample(
            0.81f, 0xFFCDCED3.toInt(), 0.04f, NimbuleMood.EVENING,
        )
        val morningSnow = WallpaperTone.fromSample(
            0.81f, 0xFFCDCED3.toInt(), 0.04f, NimbuleMood.DAY,
        )
        assertThat(eveningSnow.darkText).isTrue()
        assertThat(morningSnow.darkText).isTrue()
        assertThat(eveningSnow.ink).isEqualTo(morningSnow.ink)
    }

    @Test
    fun hybridSlotIdsExist() {
        DayPart.entries.forEach { part ->
            val id = WallpaperFamily.HYBRID.wallpaperIdFor(part)
            assertThat(NimbuleWallpaper.byId(id)).isNotNull()
        }
        assertThat(WallpaperFamily.HYBRID.wallpaperIdFor(DayPart.DAY))
            .isEqualTo("pixel_la_mer")
        assertThat(WallpaperFamily.HYBRID.wallpaperIdFor(DayPart.AFTERNOON))
            .isEqualTo("exp_jade")
        assertThat(WallpaperFamily.HYBRID.wallpaperIdFor(DayPart.EVENING))
            .isEqualTo("pixel_moth_orchid_dark")
        assertThat(WallpaperFamily.HYBRID.wallpaperIdFor(DayPart.SUNSET))
            .isEqualTo("exp_sunset")
        assertThat(WallpaperFamily.HYBRID.wallpaperIdFor(DayPart.NIGHT))
            .isEqualTo("pixel_navy_night")
    }

    @Test
    fun hybridRecipesMatchJudgedPalettes() {
        val orchid = WallpaperTone.fromRecipe(WallpaperRecipe.orchid)
        assertThat(orchid.darkText).isFalse()
        assertThat(orchid.clockFace and 0x00FFFFFF).isEqualTo(0x003D2E38)
        assertThat(orchid.clockHand).isEqualTo(0xFFE8B7D4.toInt())
        assertThat(orchid.onClock).isEqualTo(0xFFF3E8EE.toInt())

        val sea = WallpaperTone.fromRecipe(WallpaperRecipe.laMer)
        assertThat(sea.darkText).isFalse()
        assertThat(sea.clockFace and 0x00FFFFFF).isEqualTo(0x0017343C)
        assertThat(sea.clockHand).isEqualTo(0xFF6FDBD0.toInt())

        val night = WallpaperTone.fromRecipe(WallpaperRecipe.orchidDark)
        assertThat(night.darkText).isFalse()
        assertThat((night.clockFace ushr 24) and 0xFF).isLessThan(220)

        val navy = WallpaperTone.fromRecipe(WallpaperRecipe.navyNight)
        assertThat(navy.clockFace and 0x00FFFFFF).isEqualTo(0x001C2232)
        val jade = WallpaperTone.fromRecipe(WallpaperRecipe.jade)
        assertThat(jade.darkText).isFalse()
        assertThat(jade.clockHand).isEqualTo(0xFFC5E84D.toInt())

        val sunset = WallpaperTone.fromRecipe(WallpaperRecipe.sunset)
        assertThat(app.nimbule.data.AlbumArtPalette.inkOn(sunset.accent))
            .isEqualTo(sunset.onAccent)
        assertThat(sunset.onAccent).isEqualTo(0xFF15202B.toInt())
    }

    @Test
    fun peonyLightStaysLightEvenIfWallpaperIsBusy() {
        val tones = WallpaperTone.fromRecipe(WallpaperRecipe.peonyLight)
        assertThat(tones.darkText).isTrue()
        assertThat(tones.clockFace and 0x00FFFFFF).isEqualTo(0x00EEE9EC)
    }

    @Test
    fun hybridCycleIsTheLivingSequence() {
        val hybrid = DayPart.entries.map { WallpaperFamily.HYBRID.wallpaperIdFor(it) }.toSet()
        assertThat(hybrid).doesNotContain("pixel_soft")
        assertThat(hybrid).doesNotContain("pixel_landscape_night")
        assertThat(hybrid).doesNotContain("exp_peony")
        assertThat(hybrid).containsExactly(
            "pixel_moth_orchid",
            "pixel_la_mer",
            "exp_jade",
            "pixel_moth_orchid_dark",
            "exp_sunset",
            "pixel_navy_night",
        )
    }
}

class ClockFormatterTest {
    @Test
    fun formats12Hour() {
        val cal = NimbuleTime.calendar().apply {
            set(Calendar.HOUR_OF_DAY, 15)
            set(Calendar.MINUTE, 5)
        }
        assertThat(ClockFormatter.timeLabel(cal, use24Hour = false)).isEqualTo("3:05")
        assertThat(ClockFormatter.periodLabel(cal)).isEqualTo("PM")
    }

    @Test
    fun formats24Hour() {
        val cal = NimbuleTime.calendar().apply {
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 30)
        }
        assertThat(ClockFormatter.timeLabel(cal, use24Hour = true)).isEqualTo("09:30")
    }

    @Test
    fun normalizesDeviceZoneCalendarToIst() {
        val epoch = 1_705_320_000_000L // 2024-01-15 17:30 IST
        val deviceZone = Calendar.getInstance(TimeZone.getTimeZone("America/Los_Angeles")).apply {
            timeInMillis = epoch
        }

        assertThat(ClockFormatter.timeLabel(deviceZone, use24Hour = true)).isEqualTo("17:30")
        assertThat(ClockFormatter.periodLabel(deviceZone)).isEqualTo("PM")
        assertThat(ClockFormatter.dateLine(deviceZone)).isEqualTo("Mon · Jan 15")
    }
}

class NimbuleTimeTest {
    @Test
    fun formatsKnownEpochInIst() {
        // 2024-01-15 12:00:00 UTC → 17:30 IST
        val epoch = 1_705_320_000_000L
        assertThat(NimbuleTime.IST).isEqualTo(TimeZone.getTimeZone("Asia/Kolkata"))
        assertThat(NimbuleTime.hour24(epoch)).isEqualTo(17)
        assertThat(NimbuleTime.time12h(epoch)).isEqualTo("5:30 pm")
        assertThat(NimbuleTime.dayMonth(epoch)).isEqualTo("15 Jan")
        assertThat(NimbuleTime.clockTime(epoch)).isEqualTo("17:30")
        assertThat(NimbuleTime.clockDateLabel(epoch)).isEqualTo("Mon 15")
        assertThat(NimbuleTime.clockDayLine(epoch)).isEqualTo("MON · 15 JAN")
    }

    @Test
    fun nextMinuteSnapsToFollowingBoundary() {
        val midMinute = NimbuleTime.calendar().apply {
            set(2024, Calendar.JANUARY, 15, 17, 30, 40)
            set(Calendar.MILLISECOND, 250)
        }.timeInMillis
        val next = NimbuleTime.calendar(NimbuleTime.nextMinuteEpochMs(midMinute))
        assertThat(next.get(Calendar.HOUR_OF_DAY)).isEqualTo(17)
        assertThat(next.get(Calendar.MINUTE)).isEqualTo(31)
        assertThat(next.get(Calendar.SECOND)).isEqualTo(0)
        assertThat(next.get(Calendar.MILLISECOND)).isEqualTo(0)
    }

    @Test
    fun nextMinuteRollsOverMidnight() {
        val late = NimbuleTime.calendar().apply {
            set(2024, Calendar.JANUARY, 15, 23, 59, 30)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val next = NimbuleTime.calendar(NimbuleTime.nextMinuteEpochMs(late))
        assertThat(next.get(Calendar.DAY_OF_MONTH)).isEqualTo(16)
        assertThat(next.get(Calendar.HOUR_OF_DAY)).isEqualTo(0)
        assertThat(next.get(Calendar.MINUTE)).isEqualTo(0)
    }
}

class LatestPhotoCopyTest {
    @Test
    fun dateStampIsUppercaseIstDayMonth() {
        val epoch = 1_705_320_000_000L
        assertThat(app.nimbule.data.LatestPhotoCopy.dateStamp(epoch)).isEqualTo("15 JAN")
        assertThat(app.nimbule.data.LatestPhotoCopy.emptyLabel()).isEqualTo("snap something")
    }

    @Test
    fun screenshotPathsAreSkipped() {
        assertThat(app.nimbule.data.LatestPhotoCopy.isScreenshotPath("DCIM/Screenshots/1.png")).isTrue()
        assertThat(app.nimbule.data.LatestPhotoCopy.isScreenshotPath("DCIM/Camera/IMG_001.jpg")).isFalse()
    }

    @Test
    fun thumbnailCacheKeyIncludesSourceVersionAndTargetSize() {
        val photo = app.nimbule.data.LatestPhoto(
            7L, 100L, generationModified = 3L, modifiedAtEpochSec = 20L,
            volumeName = "external_primary", mediaStoreVersion = "db-v1",
        )
        val key = requireNotNull(app.nimbule.data.photoThumbnailCacheKey("content://media/7", photo, 512))
        assertThat(key).isEqualTo(
            app.nimbule.data.photoThumbnailCacheKey("content://media/7", photo, 512),
        )
        assertThat(app.nimbule.data.photoThumbnailCacheKey("content://media/8", photo, 512)).isNotEqualTo(key)
        assertThat(
            app.nimbule.data.photoThumbnailCacheKey(
                "content://media/7",
                photo.copy(generationModified = 4L),
                512,
            ),
        ).isNotEqualTo(key)
        assertThat(
            app.nimbule.data.photoThumbnailCacheKey(
                "content://media/7",
                photo.copy(mediaStoreVersion = "db-v2"),
                512,
            ),
        ).isNotEqualTo(key)
        assertThat(
            app.nimbule.data.photoThumbnailCacheKey(
                "content://media/7",
                photo.copy(volumeName = "1234-5678"),
                512,
            ),
        ).isNotEqualTo(key)
        assertThat(app.nimbule.data.photoThumbnailCacheKey("content://media/7", photo, 256)).isNotEqualTo(key)
    }

    @Test
    fun thumbnailsWithoutModificationMetadataOrAboveWidgetSizeAreNotCached() {
        val unversioned = app.nimbule.data.LatestPhoto(7L, 100L)
        val versioned = unversioned.copy(modifiedAtEpochSec = 1L)
        assertThat(app.nimbule.data.photoThumbnailCacheKey("content://media/7", unversioned, 512)).isNull()
        assertThat(app.nimbule.data.photoThumbnailCacheKey("content://media/7", versioned, 1080)).isNull()
    }

    @Test
    fun thumbnailCacheRetainsOnlyPositiveEntriesWithinBudget() {
        assertThat(app.nimbule.data.shouldRetainPhotoThumbnail(1, 100)).isTrue()
        assertThat(app.nimbule.data.shouldRetainPhotoThumbnail(100, 100)).isTrue()
        assertThat(app.nimbule.data.shouldRetainPhotoThumbnail(101, 100)).isFalse()
        assertThat(app.nimbule.data.shouldRetainPhotoThumbnail(0, 100)).isFalse()
    }

    @Test
    fun recentPoolReuseRequiresFullAccessAndUnchangedSnapshot() {
        assertThat(app.nimbule.data.canReuseRecentPool(app.nimbule.data.PhotoAccessLevel.FULL, "v1", "v1")).isTrue()
        assertThat(app.nimbule.data.canReuseRecentPool(app.nimbule.data.PhotoAccessLevel.PARTIAL_OR_TRANSIENT, "v1", "v1")).isFalse()
        assertThat(app.nimbule.data.canReuseRecentPool(app.nimbule.data.PhotoAccessLevel.FULL, "v1", "v2")).isFalse()
        assertThat(app.nimbule.data.canReuseRecentPool(app.nimbule.data.PhotoAccessLevel.FULL, null, "v1")).isFalse()
    }

    @Test
    fun partialSelectionPermissionIsTreatedConservatively() {
        assertThat(app.nimbule.data.classifyPhotoAccess(false, false)).isEqualTo(app.nimbule.data.PhotoAccessLevel.DENIED)
        assertThat(app.nimbule.data.classifyPhotoAccess(false, true)).isEqualTo(app.nimbule.data.PhotoAccessLevel.PARTIAL_OR_TRANSIENT)
        assertThat(app.nimbule.data.classifyPhotoAccess(true, true)).isEqualTo(app.nimbule.data.PhotoAccessLevel.PARTIAL_OR_TRANSIENT)
        assertThat(app.nimbule.data.classifyPhotoAccess(true, false)).isEqualTo(app.nimbule.data.PhotoAccessLevel.FULL)
    }

    @Test
    fun mediaStoreSnapshotIsOrderIndependentAndIncludesVolumeVersionAndGeneration() {
        val first = listOf(Triple("external_primary", "v1", 10L), Triple("ABCD-1234", "v2", 4L))
        val token = app.nimbule.data.photoPoolSnapshotToken(first)
        assertThat(token).isEqualTo(app.nimbule.data.photoPoolSnapshotToken(first.reversed()))
        assertThat(token).isNotEqualTo(app.nimbule.data.photoPoolSnapshotToken(first.map {
            if (it.first == "external_primary") it.copy(third = 11L) else it
        }))
    }

    @Test
    fun photoIdentityIncludesVolumeAlongsideMediaId() {
        val primary = app.nimbule.data.LatestPhoto(
            7L, 100L, volumeName = "external_primary",
        ).identity()
        val removable = app.nimbule.data.LatestPhoto(
            7L, 100L, volumeName = "ABCD-1234",
        ).identity()
        assertThat(primary.id).isEqualTo(removable.id)
        assertThat(primary).isNotEqualTo(removable)
    }

}

class AnalogScallopClockRendererTest {
    @Test
    fun noonHandsPointStraightUp() {
        val hands = AnalogScallopClockRenderer.handAngles(12, 0)
        assertThat(hands.hourDeg).isEqualTo(0f)
        assertThat(hands.minuteDeg).isEqualTo(0f)
    }

    @Test
    fun tenNineteenIsNotSevenThirty() {
        val live = AnalogScallopClockRenderer.handAngles(10, 19)
        val stuck = AnalogScallopClockRenderer.handAngles(7, 30)
        assertThat(live.minuteDeg).isWithin(0.05f).of(114f)
        assertThat(stuck.minuteDeg).isEqualTo(180f)
        assertThat(live.hourDeg).isNotEqualTo(stuck.hourDeg)
    }
}

class AlbumArtPaletteTest {
    @Test
    fun inkOnPicksContrastForLightAndDarkFills() {
        assertThat(app.nimbule.data.AlbumArtPalette.inkOn(0xFFB8E986.toInt())).isEqualTo(0xFF15202B.toInt())
        assertThat(app.nimbule.data.AlbumArtPalette.inkOn(0xFF1A1020.toInt())).isEqualTo(0xFFF8FAFC.toInt())
    }
}

class ContextualCopyTest {
    @Test
    fun eventRangeUppercasesIstTimes() {
        val epoch = 1_705_320_000_000L // 17:30 IST
        val item = CalendarItem(
            title = "Ideation",
            beginEpochMs = epoch,
            allDay = false,
            isBirthday = false,
            endEpochMs = epoch + 30L * 60_000L,
        )
        assertThat(ContextualCopy.eventRangeLabel(item, epoch)).isEqualTo("5:30 PM – 6:00 PM")
    }
}

class MoovitLineTest {
    @Test
    fun scheduleUriStaysInMoovit() {
        assertThat(MoovitLine.SCHEDULE_URI)
            .isEqualTo("moovit://line_schedule?lineId=41821328&metroId=5884")
        assertThat(MoovitLine.SCHEDULE_URI).startsWith("moovit://")
        assertThat(MoovitLine.LINE_NUMBER).isEqualTo("165")
    }
}

class Bus165ScheduleTest {
    @Test
    fun nextAfterElevenIsElevenOhFive() {
        val glance = Bus165Schedule.glance(nowMinutes = 11 * 60)
        assertThat(glance.doneToday).isFalse()
        assertThat(glance.nextLabel).isEqualTo("11:05")
        assertThat(glance.thenLabel).isEqualTo("11:25")
    }

    @Test
    fun afterLastBusPointsAtFirstTomorrow() {
        val glance = Bus165Schedule.glance(nowMinutes = 23 * 60 + 30)
        assertThat(glance.doneToday).isTrue()
        assertThat(glance.nextLabel).isEqualTo("6:10")
    }

    @Test
    fun formatsMoovitStyleTimes() {
        assertThat(Bus165Schedule.formatHm(10 * 60 + 40)).isEqualTo("10:40")
        assertThat(Bus165Schedule.upcoming(10 * 60 + 35, 3))
            .containsExactly(10 * 60 + 40, 10 * 60 + 50, 11 * 60 + 5)
            .inOrder()
    }
}

class BusPlacesTest {
    @Test
    fun homeShows165AndMetroTowardVanaz() {
        val glance = BusPlaces.glance(BusPlace.HOME, nowMinutes = 11 * 60)
        assertThat(glance.lines).hasSize(2)
        assertThat(glance.lines[0].line).isEqualTo("165")
        assertThat(glance.lines[0].nextLabel).isEqualTo("11:05")
        assertThat(glance.lines[0].shortTo).isEqualTo("Ma.Na.Pa")
        assertThat(glance.lines[1].line).isEqualTo("metro")
        assertThat(glance.lines[1].nextLabel).isEqualTo("11:00")
        assertThat(glance.lines[1].shortTo).isEqualTo("Vanaz")
        assertThat(glance.nextInMinutes).isEqualTo(0)
        assertThat(glance.nextCountdownLabel).isEqualTo("Next now")
    }

    @Test
    fun homeCountdownShowsMinutesUntilNextDeparture() {
        val glance = BusPlaces.glance(BusPlace.HOME, nowMinutes = 10 * 60 + 59)
        assertThat(glance.nextInMinutes).isEqualTo(1)
        assertThat(glance.nextCountdownLabel).isEqualTo("in 1m")
    }

    @Test
    fun countdownIsDoneWhenNoRouteHasAnotherDepartureToday() {
        val glance = BusPlaces.glance(BusPlace.RAMWADI, nowMinutes = 24 * 60 - 1)
        assertThat(glance.nextInMinutes).isNull()
        assertThat(glance.nextCountdownLabel).isEqualTo("Done today")
    }

    @Test
    fun metroDisplayLabelIsCapitalizedWithoutChangingScheduleIdentity() {
        assertThat(BusPlaces.displayLine("metro")).isEqualTo("Metro")
        assertThat(BusPlaces.homeMetro.line).isEqualTo("metro")
    }

    @Test
    fun ramwadiShowsBothLines() {
        val glance = BusPlaces.glance(BusPlace.RAMWADI, nowMinutes = 11 * 60)
        assertThat(glance.lines).hasSize(3)
        assertThat(glance.lines[0].line).isEqualTo("165")
        assertThat(glance.lines[0].nextLabel).isEqualTo("11:06")
        assertThat(glance.lines[0].shortTo).isEqualTo("Vadgaon")
        assertThat(glance.lines[1].line).isEqualTo("133A")
        assertThat(glance.lines[1].nextLabel).isEqualTo("11:22")
        assertThat(glance.lines[1].shortTo).isEqualTo("Columbia")
        assertThat(glance.lines[2].line).isEqualTo("149")
        assertThat(glance.lines[2].nextLabel).isEqualTo("11:01")
        assertThat(glance.lines[2].shortTo).isEqualTo("Hadapsar")
    }

    @Test
    fun ramwadiAlternatePicksSoonestOfPool() {
        val glance = BusPlaces.glance(BusPlace.RAMWADI, nowMinutes = 12 * 60 + 50)
        assertThat(glance.lines[2].line).isEqualTo("149")
        assertThat(glance.lines[2].nextLabel).isEqualTo("12:51")
        val later = BusPlaces.glance(BusPlace.RAMWADI, nowMinutes = 13 * 60 + 1)
        assertThat(later.lines[2].line).isEqualTo("149")
        assertThat(later.lines[2].nextLabel).isEqualTo("13:06")
        val evening = BusPlaces.glance(BusPlace.RAMWADI, nowMinutes = 22 * 60 + 40)
        assertThat(evening.lines[2].line).isEqualTo("200")
        assertThat(evening.lines[2].nextLabel).isEqualTo("22:42")
    }

    @Test
    fun manapaShowsBothLines() {
        val glance = BusPlaces.glance(BusPlace.MANAPA, nowMinutes = 11 * 60)
        assertThat(glance.lines).hasSize(3)
        assertThat(glance.lines[0].line).isEqualTo("165")
        assertThat(glance.lines[0].nextLabel).isEqualTo("11:00")
        assertThat(glance.lines[1].line).isEqualTo("133A")
        assertThat(glance.lines[1].nextLabel).isEqualTo("11:00")
        assertThat(glance.lines[2].line).isEqualTo("metro")
        assertThat(glance.lines[2].nextLabel).isEqualTo("11:05")
        assertThat(glance.lines[2].shortTo).isEqualTo("Ramwadi")
    }

    @Test
    fun afterLastRamwadi165PointsAtFirstTomorrow() {
        val glance = BusPlaces.glance(BusPlace.RAMWADI, nowMinutes = 22 * 60 + 40)
        assertThat(glance.lines[0].doneToday).isTrue()
        assertThat(glance.lines[0].nextLabel).isEqualTo("5:36")
        assertThat(glance.lines[1].doneToday).isTrue()
        assertThat(glance.lines[1].nextLabel).isEqualTo("5:37")
    }

    @Test
    fun cyclesHomeRamwadiManapa() {
        assertThat(BusPlace.HOME.next()).isEqualTo(BusPlace.RAMWADI)
        assertThat(BusPlace.RAMWADI.next()).isEqualTo(BusPlace.MANAPA)
        assertThat(BusPlace.MANAPA.next()).isEqualTo(BusPlace.HOME)
    }

    @Test
    fun savedTimetableCounts() {
        assertThat(BusPlaces.home165.departures).hasSize(Bus165Schedule.departures.size)
        assertThat(BusPlaces.ramwadi165.departures).hasSize(57)
        assertThat(BusPlaces.manapa165.departures).hasSize(57)
        assertThat(BusPlaces.ramwadi133a.departures).hasSize(41)
        assertThat(BusPlaces.manapa133a.departures).hasSize(41)
        assertThat(BusPlaces.ramwadi149.departures).hasSize(87)
        assertThat(BusPlaces.ramwadi200.departures).hasSize(31)
        assertThat(BusPlaces.ramwadi376a.departures).hasSize(6)
        assertThat(BusPlaces.ramwadiMs20a.departures).hasSize(4)
        assertThat(BusPlaces.homeMetro.departures).hasSize(131)
        assertThat(BusPlaces.manapaMetro.departures).hasSize(131)
        assertThat(BusPlaces.homeMetro.departures.first()).isEqualTo(6 * 60)
        assertThat(BusPlaces.manapaMetro.departures.first()).isEqualTo(6 * 60 + 17)
        assertThat(BusPlaces.busRoutes(BusPlace.HOME).map { it.line }).containsExactly("165")
        assertThat(BusPlaces.metroRoutes(BusPlace.HOME).map { it.line }).containsExactly("metro")
        assertThat(BusPlaces.metroRoutes(BusPlace.RAMWADI)).isEmpty()
        assertThat(BusPlaces.metroRoutes(BusPlace.MANAPA).map { it.to }).containsExactly("Ramwadi")
    }
}

class MetroAquaTest {
    @Test
    fun sambhajiOffsetMatchesVerifiedPeakSwitch() {
        val sambhaji = MetroAqua.shifted(MetroAqua.SAMBHAJI_FROM_VANAZ)
        assertThat(Bus165Schedule.formatHm(sambhaji.first())).isEqualTo("6:13")
        assertThat(sambhaji).containsAtLeast(
            7 * 60 + 53,
            8 * 60 + 3,
            8 * 60 + 13,
            8 * 60 + 19,
        ).inOrder()
    }
}

class UnlockDebounceTest {
    @Test
    fun allowsFirstEventAndElapsedTimeResetAfterReboot() {
        assertThat(UnlockDebounce.shouldShuffle(0L, 10_000L, 1_200L)).isTrue()
        assertThat(UnlockDebounce.shouldShuffle(50_000L, 100L, 1_200L)).isTrue()
        assertThat(UnlockDebounce.shouldShuffle(10_000L, 10_500L, 1_200L)).isFalse()
        assertThat(UnlockDebounce.shouldShuffle(10_000L, 11_200L, 1_200L)).isTrue()
    }
}

class PolaroidRequestPolicyTest {
    @Test
    fun pendingManualShuffleIsNotReplacedByRestore() {
        assertThat(PolaroidFastPush.shouldReplacePending(queuedIsShuffle = true, incomingIsShuffle = false))
            .isFalse()
        assertThat(PolaroidFastPush.shouldReplacePending(queuedIsShuffle = false, incomingIsShuffle = true))
            .isTrue()
    }

    @Test
    fun receiverCompletionIsExactlyOnce() {
        var calls = 0
        val completion = PolaroidFastPush.Completion { calls++ }
        completion.finish()
        completion.finish()
        assertThat(calls).isEqualTo(1)
    }

    @Test
    fun completionReportsOneTerminalOutcomeExactlyOnce() {
        var completionCalls = 0
        val outcomes = mutableListOf<PolaroidFastPush.Outcome>()
        val completion = PolaroidFastPush.Completion(
            { completionCalls++ },
            { outcomes += it },
        )
        completion.finish(PolaroidFastPush.Outcome.SUPERSEDED)
        completion.finish(PolaroidFastPush.Outcome.PUBLISHED_SUCCESSFULLY)
        assertThat(completionCalls).isEqualTo(1)
        assertThat(outcomes).containsExactly(PolaroidFastPush.Outcome.SUPERSEDED)
    }
}
