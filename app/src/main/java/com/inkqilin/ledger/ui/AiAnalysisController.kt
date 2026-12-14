package com.inkqilin.ledger.ui

import com.inkqilin.ledger.service.AiApiMode

import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.service.AIAnalysisService
import com.inkqilin.ledger.service.AiAnalysisResult
import com.inkqilin.ledger.util.AiDataRange
import com.inkqilin.ledger.util.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

/** AI 分析状态与执行（与账单域解耦）。 */
class AiAnalysisController(
    private val themeManager: ThemeManager,
    private val scope: CoroutineScope,
    private val loadTransactions: suspend () -> List<Transaction>,
) {
    private val _aiAnalysisResult = MutableStateFlow<AiAnalysisResult?>(null)
    val aiAnalysisResult: StateFlow<AiAnalysisResult?> = _aiAnalysisResult.asStateFlow()

    private val _aiAnalysisLoading = MutableStateFlow(false)
    val aiAnalysisLoading: StateFlow<Boolean> = _aiAnalysisLoading.asStateFlow()

    private var analysisJob: kotlinx.coroutines.Job? = null

    private val _aiAnalysisFailed = MutableStateFlow(false)
    val aiAnalysisFailed: StateFlow<Boolean> = _aiAnalysisFailed.asStateFlow()

    fun loadCachedAiResult() {
        scope.launch {
            val score = themeManager.aiScore.first()
            val label = themeManager.aiScoreLabel.first()
            val explanation = themeManager.aiScoreExplanation.first()
            val alertsJson = themeManager.aiAlertsJson.first()
            val failed = themeManager.aiAnalysisFailed.first()

            if (score != null) {
                _aiAnalysisResult.value = AiAnalysisResult(
                    score = score,
                    scoreLabel = label,
                    scoreExplanation = explanation,
                    alerts = AIAnalysisService.deserializeAlerts(alertsJson),
                    rangeLabel = themeManager.aiReportRange.first(),
                    generatedAt = themeManager.aiReportTime.first(),
                )
            }
            _aiAnalysisFailed.value = failed
        }
    }

    fun runAiAnalysis(
        isSmartMode: () -> Boolean,
        apiKey: () -> String,
        baseUrl: () -> String,
        model: () -> String,
        dataRange: () -> AiDataRange,
        mode: () -> AiApiMode,
        monthStartDay: Int,
    ) {
        if (_aiAnalysisLoading.value) return
        if (!isSmartMode()) return
        val selectedRange = dataRange()
        val selectedKey = apiKey()
        val selectedUrl = baseUrl()
        val selectedModel = model()
        val selectedMode = mode()
        _aiAnalysisLoading.value = true
        analysisJob = scope.launch {
            if (selectedKey.isBlank()) {
                _aiAnalysisFailed.value = true
                _aiAnalysisLoading.value = false
                return@launch
            }

            _aiAnalysisLoading.value = true
            _aiAnalysisFailed.value = false

            try {
                val transactions = loadTransactions()
                val result = AIAnalysisService.analyze(
                    transactions,
                    selectedRange,
                    selectedKey,
                    selectedUrl,
                    selectedModel,
                    selectedMode,
                    monthStartDay,
                )
                val completed = result.copy(rangeLabel = selectedRange.label, generatedAt = System.currentTimeMillis())
                val alertsJson = AIAnalysisService.serializeAlerts(result.alerts)
                themeManager.saveAiAnalysisResult(
                    result.score,
                    result.scoreLabel,
                    result.scoreExplanation,
                    alertsJson,
                    selectedRange.label,
                    completed.generatedAt!!,
                )
                _aiAnalysisResult.value = completed
                _aiAnalysisFailed.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                themeManager.markAiAnalysisFailed()
                _aiAnalysisFailed.value = true
            } finally {
                _aiAnalysisLoading.value = false
            }
        }
    }
    fun cancelAnalysis() { analysisJob?.cancel() }
}
