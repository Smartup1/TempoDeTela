package com.example.tempodetela

import org.junit.Assert.*
import org.junit.Test

class ChallengeBankTest {
    @Test fun disabledChallengesAwardNothing() {
        assertEquals(0, BonusRules.available(ChallengeConfig(), 0))
    }

    @Test fun rewardNeverExceedsDailyLimit() {
        val config = ChallengeConfig(enabled = true, reward = 5, dailyLimit = 12)
        assertEquals(5, BonusRules.available(config, 0))
        assertEquals(2, BonusRules.available(config, 10))
        assertEquals(0, BonusRules.available(config, 12))
        assertEquals(0, BonusRules.available(config, 18))
        assertEquals(0, BonusRules.available(config.copy(subjects = emptySet()), 0))
    }

    @Test fun dailyBudgetResetsOnlyWhenDateAdvances() {
        assertEquals(0, BonusRules.usedToday(10L, Long.MIN_VALUE, 0))
        assertEquals(5, BonusRules.usedToday(10L, 10L, 5))
        assertEquals(0, BonusRules.usedToday(11L, 10L, 5))
        assertEquals(5, BonusRules.usedToday(9L, 10L, 5))
    }

    @Test fun questionsHaveOneCorrectAnswerAndFourUniqueChoices() {
        for (subject in ChallengeSubject.values()) {
            for (level in 0..2) {
                val seen = mutableSetOf<String>()
                repeat(3) {
                    val question = ChallengeBank.next(subject, level, seen)
                    assertTrue(question.prompt.isNotBlank())
                    assertTrue(seen.add(question.prompt))
                    assertEquals(4, question.choices.size)
                    assertEquals(4, question.choices.distinct().size)
                    assertEquals(1, question.choices.count { it == question.answer })
                }
            }
        }
    }
}
