package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BodyProfileRulesTest {
    private val today = LocalDate.of(2026, 12, 15)

    private fun profile(
        gender: String = "male",
        birth: String = "1990-01",
        height: Double = 175.0,
        weight: Double = 70.0,
        factor: Double = 1.55
    ) = BodyProfile(gender, birth, height, weight, factor)

    @Test
    fun `standard activity factors retain original values names and descriptions`() {
        val factors = BodyProfileRules.standardActivityFactors
        assertEquals(listOf(1.2, 1.375, 1.55, 1.725, 1.9), factors.map { it.value })
        assertEquals(listOf("久坐", "轻度", "中度", "高强度", "极高"), factors.map { it.name })
        assertTrue(factors.all { it.description.isNotBlank() })
    }

    @Test
    fun `profile validation follows original inclusive bounds and birth month rules`() {
        assertTrue(BodyProfileRules.validateProfile(profile(), today).isEmpty())
        assertTrue(BodyProfileRules.validateProfile(profile(height = 100.0, weight = 20.0, factor = 1.0), today).isEmpty())
        assertTrue(BodyProfileRules.validateProfile(profile(height = 250.0, weight = 300.0, factor = 2.5), today).isEmpty())

        assertTrue(BodyProfileRules.validateProfile(profile(height = 99.9), today).any { it.field == BodyField.HEIGHT })
        assertTrue(BodyProfileRules.validateProfile(profile(weight = 300.1), today).any { it.field == BodyField.WEIGHT })
        assertTrue(BodyProfileRules.validateProfile(profile(factor = 0.99), today).any { it.field == BodyField.ACTIVITY_FACTOR })
        assertTrue(BodyProfileRules.validateProfile(profile(factor = 2.51), today).any { it.field == BodyField.ACTIVITY_FACTOR })
        assertTrue(BodyProfileRules.validateProfile(profile(gender = "other"), today).any { it.field == BodyField.GENDER })
        assertTrue(BodyProfileRules.validateProfile(profile(birth = "1899-12"), today).any { it.field == BodyField.BIRTH_YEAR_MONTH })
        assertTrue(BodyProfileRules.validateProfile(profile(birth = "2027-01"), today).any { it.field == BodyField.BIRTH_YEAR_MONTH })
        assertTrue(BodyProfileRules.validateProfile(profile(birth = "2000-13"), today).any { it.field == BodyField.BIRTH_YEAR_MONTH })
        assertTrue(BodyProfileRules.validateProfile(profile(birth = "2000-1"), today).any { it.field == BodyField.BIRTH_YEAR_MONTH })
        assertTrue(BodyProfileRules.validateProfile(profile(height = Double.NaN), today).any { it.field == BodyField.HEIGHT })
    }

    @Test
    fun `age uses calendar year and month without depending on the day`() {
        assertEquals(36, BodyProfileRules.age("1990-01", today))
        assertEquals(36, BodyProfileRules.age("1990-12", LocalDate.of(2026, 12, 1)))
        assertEquals(35, BodyProfileRules.age("1990-12", LocalDate.of(2026, 11, 30)))
        assertEquals(0, BodyProfileRules.age("2026-12", today))
        assertEquals(0, BodyProfileRules.age("not-a-month", today))
    }

    @Test
    fun `male and female fixed samples match original Mifflin St Jeor rounding`() {
        val male = profile()
        assertEquals(1618.8, BodyProfileRules.bmr(male, today)!!, 0.0)
        assertEquals(2509.0, BodyProfileRules.tdee(male, today)!!, 0.0)

        val female = profile(gender = "female", birth = "1990-01", height = 165.0, weight = 55.0, factor = 1.2)
        assertEquals(1240.3, BodyProfileRules.bmr(female, today)!!, 0.0)
        assertEquals(1488.0, BodyProfileRules.tdee(female, today)!!, 0.0)
    }

    @Test
    fun `metrics are unavailable until all original inputs are usable`() {
        assertNull(BodyProfileRules.bmr(profile(birth = "2026-12"), today))
        assertNull(BodyProfileRules.bmr(profile(height = 0.0), today))
        assertNull(BodyProfileRules.bmr(profile(gender = "unknown"), today))
        assertNull(BodyProfileRules.tdee(profile(factor = 0.5), today))
        assertEquals(1618.8, BodyProfileRules.bmr(profile(factor = 0.5), today)!!, 0.0)
    }

    @Test
    fun `existing training rule entry points expose the same body calculations`() {
        val value = profile()
        assertEquals(BodyProfileRules.bmr(value, today), TrainingRules.bmr(value, today))
        assertEquals(BodyProfileRules.tdee(value, today), TrainingRules.tdee(value, today))
    }

    @Test
    fun `weight entry validation rejects invalid future and out of range values`() {
        assertTrue(BodyProfileRules.validateWeight("2026-12-15", 70.0, today).isEmpty())
        assertTrue(BodyProfileRules.validateWeight("2026-12-14", 20.0, today).isEmpty())
        assertTrue(BodyProfileRules.validateWeight("2026-12-14", 300.0, today).isEmpty())
        assertFalse(BodyProfileRules.validateWeight("2026-12-16", 70.0, today).isEmpty())
        assertFalse(BodyProfileRules.validateWeight("2026-02-30", 70.0, today).isEmpty())
        assertFalse(BodyProfileRules.validateWeight("2026-12-14", 19.9, today).isEmpty())
        assertFalse(BodyProfileRules.validateWeight("2026-12-14", 300.1, today).isEmpty())
    }
}
