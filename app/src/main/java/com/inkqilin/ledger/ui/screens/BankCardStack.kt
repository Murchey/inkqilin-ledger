package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.ui.component.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.FormatMoney
import kotlin.math.abs

@Composable
internal fun BankCardStack(accounts: List<BankAccountBalance>, currencyCodes: List<String>, onManage: () -> Unit, currencyCard: @Composable (String) -> Unit) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val cards = (currencyCodes.ifEmpty { listOf("") }.map { "currency:" + it }) + accounts.map { "bank:" + it.account.id }
    val index = cards.indexOf(selectedId).coerceAtLeast(0)
    val current = cards[index]
    fun neighbor(direction: Int) = cards[(index + direction + cards.size) % cards.size]
    val scope = rememberCoroutineScope()
    val offset = remember(current, cards) { mutableFloatStateOf(0f) }
    var direction by remember(current, cards) { mutableIntStateOf(1) }
    var reveal by remember(current, cards) { mutableStateOf(false) }
    var settleJob by remember(current, cards) { mutableStateOf<Job?>(null) }
    DisposableEffect(current, cards) { onDispose { settleJob?.cancel() } }
    val shape = RoundedCornerShape(28.dp)
    val palette = LiquidColors.of(MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val render: @Composable (String, Boolean) -> Unit = { id, preview ->
        val account = accounts.firstOrNull { "bank:" + it.account.id == id }
        if (account == null) currencyCard(id.removePrefix("currency:")) else BankFace(account, if (preview) null else onManage)
    }
    Column {
        Box(
            Modifier.fillMaxWidth().clipToBounds().padding(top = 22.dp)
                .semantics {
                    stateDescription = "第 " + (index + 1) + " 张，共 " + cards.size + " 张"
                    customActions = listOf(
                        CustomAccessibilityAction("上一张卡片") { selectedId = neighbor(-1); true },
                        CustomAccessibilityAction("下一张卡片") { selectedId = neighbor(1); true },
                    )
                }
                .pointerInput(cards, current) {
                    fun settle(turn: Boolean) {
                        val targetId = neighbor(direction)
                        val target = if (turn) -direction * size.width * 1.15f else 0f
                        settleJob = scope.launch {
                            animate(offset.floatValue, target, animationSpec = tween(if (turn) 210 else 180)) { value, _ ->
                                offset.floatValue = value
                            }
                            if (turn) selectedId = targetId else reveal = false
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { settleJob?.cancel() },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            offset.floatValue += amount
                            direction = if (offset.floatValue < 0f) 1 else -1
                            reveal = true
                        },
                        onDragEnd = { settle(abs(offset.floatValue) >= size.width * 0.23f) },
                        onDragCancel = { settle(false) },
                    )
                }
        ) {
            if (cards.size > 2) Box(Modifier.matchParentSize().padding(horizontal = 40.dp).offset(y = (-18).dp).clip(shape).background(palette.brand.copy(alpha = 0.10f)))
            Box(Modifier.matchParentSize().padding(horizontal = 28.dp).offset(y = (-9).dp).clip(shape).background(palette.brand.copy(alpha = 0.20f)))
            if (reveal) {
                Box(Modifier.matchParentSize().clipToBounds().clearAndSetSemantics {}.graphicsLayer {
                    val progress = (abs(offset.floatValue) / (size.width * 0.40f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    scaleX = 0.94f + 0.06f * progress
                    scaleY = scaleX
                }) { render(neighbor(direction), true) }
            }
            Box(Modifier.fillMaxWidth().graphicsLayer {
                translationX = offset.floatValue
                rotationZ = (offset.floatValue / size.width.coerceAtLeast(1f) * 16f).coerceIn(-14f, 14f)
            }) { render(current, false) }
        }
        Text("左右滑动 · " + (index + 1) + " / " + cards.size,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BankFace(active: BankAccountBalance, onManage: (() -> Unit)?) {
    val palette = LiquidColors.of(MaterialTheme.colorScheme.background.luminance() < 0.5f)
    LiquidCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp), material = LiquidMaterial.Hero, size = LiquidSize.Lg,
        isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = palette.brand)
                Spacer(Modifier.width(10.dp))
                Text(active.account.bankName.ifBlank { "银行卡" }, style = LiquidType.CardTitle)
            }
            Icon(Icons.Default.CreditCard, contentDescription = "银行卡", tint = palette.brand)
        }
        Spacer(Modifier.height(24.dp))
        Text(active.account.name, style = LiquidType.Caption)
        Spacer(Modifier.height(8.dp))
        Text(active.account.currency + " " + FormatMoney(active.balance), style = LiquidType.DisplayL.tabularNumbers(), maxLines = 1)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (active.account.lastFour.isBlank()) "当前余额" else "•••• " + active.account.lastFour, style = LiquidType.Caption)
            if (onManage != null) TextButton(onClick = onManage) { Text("管理银行卡") }
        }
    }
}
