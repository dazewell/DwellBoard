// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.dwell.learning

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class PickedLearningTest {
    @Test fun offLearnsEverythingWithoutLookingUp() {
        assertTrue(PickedLearning.shouldLearn(false, false) { fail("lookup while off") })
        assertTrue(PickedLearning.shouldLearn(false, true) { fail("lookup while off") })
    }

    @Test fun pickedWordIsLearnedWithoutLookingUp() {
        assertTrue(PickedLearning.shouldLearn(true, true) { fail("lookup for a picked word") })
    }

    @Test fun typedWordIsLearnedOnlyWhenKnown() {
        assertTrue(PickedLearning.shouldLearn(true, false) { true })
        assertFalse(PickedLearning.shouldLearn(true, false) { false })
    }

    @Test fun pickedNewWordIsValidOnlyWhenOn() {
        assertTrue(PickedLearning.learnAsValid(true, true, false))
        assertFalse(PickedLearning.learnAsValid(false, true, false))
        assertFalse(PickedLearning.learnAsValid(true, false, false))
        assertTrue(PickedLearning.learnAsValid(false, false, true))
    }

    @Test fun onlyTheTappedFormCountsAsConfirmed() {
        assertTrue(PickedLearning.learnsTappedForm(true, "zorblat", "zorblat"))
        assertFalse(PickedLearning.learnsTappedForm(true, "Monday", "monday"))
        assertFalse(PickedLearning.learnsTappedForm(false, "zorblat", "zorblat"))
    }

    @Test fun typedWordGoesLeftOfTheCenter() {
        assertEquals(2, PickedLearning.typedWordIndex(TypedWordPosition.LEFT, 4, 2))
        assertEquals(2, PickedLearning.typedWordIndex(TypedWordPosition.LEFT, 2, 1))
        assertEquals(1, PickedLearning.typedWordIndex(TypedWordPosition.LEFT, 1, 1))
        assertEquals(1, PickedLearning.typedWordIndex(TypedWordPosition.LEFT, 1, 2))
    }

    @Test fun typedWordGoesRightOfTheCenter() {
        assertEquals(3, PickedLearning.typedWordIndex(TypedWordPosition.RIGHT, 4, 2))
        assertEquals(3, PickedLearning.typedWordIndex(TypedWordPosition.RIGHT, 3, 1))
        // one suggestion: nothing to its right, so the typed word takes the left slot
        assertEquals(2, PickedLearning.typedWordIndex(TypedWordPosition.RIGHT, 2, 1))
        assertEquals(1, PickedLearning.typedWordIndex(TypedWordPosition.RIGHT, 1, 1))
    }

    @Test fun centerKeepsTheDefaultIndex() {
        assertEquals(1, PickedLearning.typedWordIndex(TypedWordPosition.CENTER, 4, 1))
        assertEquals(2, PickedLearning.typedWordIndex(TypedWordPosition.CENTER, 4, 2))
    }
}
