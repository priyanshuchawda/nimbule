package app.nimbule

import app.nimbule.data.MusicActionPolicy
import app.nimbule.data.MusicCustomActionDescriptor
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MusicActionPolicyTest {
    @Test
    fun shuffleRequiresAnExplicitlyAdvertisedShuffleAction() {
        val actions = listOf(
            MusicCustomActionDescriptor("player.like", "Like"),
            MusicCustomActionDescriptor("player.shuffle_toggle", "Toggle random order"),
        )

        assertThat(MusicActionPolicy.shuffleAction(actions)?.action)
            .isEqualTo("player.shuffle_toggle")
        assertThat(
            MusicActionPolicy.shuffleAction(
                listOf(MusicCustomActionDescriptor("player.next", "Next track")),
            ),
        ).isNull()
        assertThat(MusicActionPolicy.shuffleAction(emptyList())).isNull()
    }

    @Test
    fun shuffleLabelCanAdvertiseProviderDefinedAction() {
        val action = MusicActionPolicy.shuffleAction(
            listOf(MusicCustomActionDescriptor("player.mode", "Shuffle")),
        )
        assertThat(action?.action).isEqualTo("player.mode")
    }

    @Test
    fun compatibilityShuffleRequiresAdvertisedCapabilityAndKnownState() {
        val flag = 1L shl 21
        assertThat(
            MusicActionPolicy.compatibleShuffleTargetMode(
                advertisedActions = flag,
                shuffleActionFlag = flag,
                currentMode = 0,
                invalidMode = -1,
                noneMode = 0,
                allMode = 1,
            ),
        ).isEqualTo(1)
        assertThat(
            MusicActionPolicy.compatibleShuffleTargetMode(
                advertisedActions = flag,
                shuffleActionFlag = flag,
                currentMode = 1,
                invalidMode = -1,
                noneMode = 0,
                allMode = 1,
            ),
        ).isEqualTo(0)
        assertThat(
            MusicActionPolicy.compatibleShuffleTargetMode(
                advertisedActions = 0,
                shuffleActionFlag = flag,
                currentMode = 0,
                invalidMode = -1,
                noneMode = 0,
                allMode = 1,
            ),
        ).isNull()
        assertThat(
            MusicActionPolicy.compatibleShuffleTargetMode(
                advertisedActions = flag,
                shuffleActionFlag = flag,
                currentMode = -1,
                invalidMode = -1,
                noneMode = 0,
                allMode = 1,
            ),
        ).isNull()
    }

    @Test
    fun transportDispatchOccursBeforeWidgetRefreshIsScheduled() {
        val events = mutableListOf<String>()

        MusicActionPolicy.dispatchThenRefresh(
            dispatch = { events += "player-command"; "sent" },
            refresh = { events += "refresh-scheduled" },
        )

        assertThat(events).containsExactly("player-command", "refresh-scheduled").inOrder()
    }

    @Test
    fun everyIntentionalSkipRemainsASeparateCommand() {
        var nextCalls = 0
        repeat(3) {
            MusicActionPolicy.dispatchThenRefresh(
                dispatch = { ++nextCalls },
                refresh = {},
            )
        }
        assertThat(nextCalls).isEqualTo(3)
    }
}
