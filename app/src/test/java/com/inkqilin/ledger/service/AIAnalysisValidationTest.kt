package com.inkqilin.ledger.service

import org.junit.Assert.*
import org.junit.Test

class AIAnalysisValidationTest {
    @Test fun requiresScoreAndExplanationAndCapsAlerts() {
        try { AIAnalysisService.parseAiResponse("{\"score\":120,\"scoreExplanation\":\"x\"}"); fail("score range") } catch (_: IllegalArgumentException) { }
        try { AIAnalysisService.parseAiResponse("{\"score\":70}"); fail("explanation required") } catch (_: Exception) { }
        val alerts = (1..5).joinToString(",") { "{\"title\":\"$it\",\"detail\":\"d\"}" }
        assertEquals(3, AIAnalysisService.parseAiResponse("{\"score\":70,\"scoreExplanation\":\"ok\",\"alerts\":[$alerts]}").alerts.size)
    }
}
