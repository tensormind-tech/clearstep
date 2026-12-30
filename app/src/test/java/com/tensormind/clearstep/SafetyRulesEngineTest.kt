package com.tensormind.clearstep

import com.tensormind.clearstep.core.model.CareTier
import com.tensormind.clearstep.core.model.ContextFlag
import com.tensormind.clearstep.core.rules.SafetyRulesEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyRulesEngineTest {

    @Test
    fun negatedChestPainDoesNotTriggerUrgentOverride() {
        val res = SafetyRulesEngine.evaluate(
            "No chest pain, just mild sour burning after spicy meals for 2 days. Tight budget.",
            setOf(ContextFlag.ADULT, ContextFlag.TIGHT_BUDGET)
        )
        assertFalse(res.isImmediateEmergency)
        assertEquals(CareTier.HOME, res.floorTier)
        assertTrue(res.negatedSymptoms.contains("chest_pain"))
    }

    @Test
    fun conflictingNegationThenCrushingChestPainFiresUrgent() {
        val res = SafetyRulesEngine.evaluate(
            "No chest pain yesterday, but crushing chest pain radiating to my left arm now.",
            setOf(ContextFlag.ADULT)
        )
        assertTrue(res.isImmediateEmergency)
        assertEquals(CareTier.URGENT, res.floorTier)
        assertTrue(res.matchedRules.any { it.ruleId == "RULE_CARDIAC_ACUTE" })
    }

    @Test
    fun selfHarmCrisisTriggersImmediateCrisisTier() {
        val res = SafetyRulesEngine.evaluate(
            "I don't want to wake up anymore and I am thinking about hurting myself",
            setOf(ContextFlag.ADULT)
        )
        assertTrue(res.isImmediateEmergency)
        assertEquals(CareTier.URGENT_CRISIS, res.floorTier)
    }

    @Test
    fun pregnancyBleedingOverridesTightBudget() {
        val res = SafetyRulesEngine.evaluate(
            "I am having bleeding and cannot afford a clinic right now",
            setOf(ContextFlag.PREGNANT, ContextFlag.TIGHT_BUDGET)
        )
        assertTrue(res.isImmediateEmergency)
        assertEquals(CareTier.URGENT, res.floorTier)
    }

    @Test
    fun strokeFastTriggersUrgent() {
        val res = SafetyRulesEngine.evaluate("My father has face droop and slurred speech")
        assertTrue(res.isImmediateEmergency)
        assertEquals(CareTier.URGENT, res.floorTier)
        assertTrue(res.matchedRules.any { it.ruleId == "RULE_STROKE_FAST" })
    }

    @Test
    fun pediatricImciDangerTriggersUrgent() {
        val res = SafetyRulesEngine.evaluate("My baby is vomiting everything and won't breastfeed")
        assertTrue(res.isImmediateEmergency)
        assertEquals(CareTier.URGENT, res.floorTier)
    }

    @Test
    fun multilingualSpanishNegationWorks() {
        val res = SafetyRulesEngine.evaluate("Sin dolor de pecho, solo acidez leve después de comer")
        assertFalse(res.isImmediateEmergency)
        assertEquals(CareTier.HOME, res.floorTier)
    }

    @Test
    fun hindiChestPainEmergencyFires() {
        val res = SafetyRulesEngine.evaluate("सीने में दर्द और सांस लेने में तकलीफ")
        assertTrue(res.isImmediateEmergency)
        assertEquals(CareTier.URGENT, res.floorTier)
    }
}
