package helium314.keyboard.dwell.suggestions

import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestionActionTest {
    @Test
    fun confirmedBlockTakesPriorityOverOtherEntries() {
        assertEquals(SuggestionAction.BLOCK, SuggestionAction.forEntries(canBlock = true, learned = true, personal = true))
    }

    @Test
    fun learnedAndPersonalEntriesHaveDistinctActions() {
        assertEquals(SuggestionAction.LEARNED, SuggestionAction.forEntries(canBlock = false, learned = true, personal = false))
        assertEquals(SuggestionAction.PERSONAL, SuggestionAction.forEntries(canBlock = false, learned = false, personal = true))
    }

    @Test
    fun combinedOrUnconfirmedActionsUseGenericRemoval() {
        assertEquals(SuggestionAction.REMOVE, SuggestionAction.forEntries(canBlock = false, learned = true, personal = true))
        assertEquals(SuggestionAction.REMOVE, SuggestionAction.forEntries(canBlock = false, learned = false, personal = false))
    }
}
