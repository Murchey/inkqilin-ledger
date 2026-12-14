package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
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
    val backgroundLayers = bankStackBackgroundLayers(cards.size)
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val layerStep = 44.dp * fontScale
    // 固定牌位高度；随系统字号调整，不随顶卡内容或拖动变化。
    val faceHeight = 220.dp + 112.dp * (fontScale - 1f)
    val shape = RoundedCornerShape(28.dp)
    val render: @Composable (String, Boolean) -> Unit = { id, preview ->
        val account = accounts.firstOrNull { "bank:" + it.account.id == id }
        if (account == null) currencyCard(id.removePrefix("currency:")) else BankFace(account, if (preview) null else onManage)
    }
    Column(Modifier.zIndex(if (reveal) 1f else 0f)) {
        Box(
            Modifier.fillMaxWidth().padding(top = layerStep * backgroundLayers).height(faceHeight)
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
                        val target = if (turn) -direction * size.height * 1.15f else 0f
                        settleJob = scope.launch {
                            animate(offset.floatValue, target, animationSpec = tween(if (turn) 210 else 180)) { value, _ ->
                                offset.floatValue = value
                            }
                            if (turn) selectedId = targetId else reveal = false
                        }
                    }
                    detectVerticalDragGestures(
                        onDragStart = { settleJob?.cancel() },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            offset.floatValue += amount
                            direction = if (offset.floatValue < 0f) 1 else -1
                            reveal = true
                        },
                        onDragEnd = { settle(abs(offset.floatValue) >= size.height * 0.23f) },
                        onDragCancel = { settle(false) },
                    )
                }
        ) {
            (backgroundLayers downTo 1).forEach { depth ->
                val behind = neighbor(depth)
                val account = accounts.firstOrNull { "bank:" + it.account.id == behind }
                Box(
                    Modifier.matchParentSize()
                        .padding(horizontal = (16 + depth * 7).dp)
                        .offset(y = -(layerStep * depth))
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), shape),
                ) {
                    Row(
                        Modifier.fillMaxWidth().height(layerStep).padding(horizontal = 18.dp)
                            .testTag("bank-stack-header-" + depth).clearAndSetSemantics {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (account != null) {
                            BankBrandIcon(bankBrandFor(account.account), Modifier.size(24.dp))
                        } else {
                            Icon(Icons.Default.CurrencyExchange, contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                        Text(
                            account?.account?.bankName?.ifBlank { account.account.name }
                                ?: behind.removePrefix("currency:").ifBlank { "币种总览" },
                            style = LiquidType.Caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (reveal) {
                Box(Modifier.matchParentSize().clearAndSetSemantics {}.graphicsLayer {
                    val progress = (abs(offset.floatValue) / (size.height * 0.40f).coerceAtLeast(1f)).coerceIn(0f, 1f)
                    scaleX = 0.94f + 0.06f * progress
                    scaleY = scaleX
                }) { render(neighbor(direction), true) }
            }
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationY = offset.floatValue
                rotationZ = (offset.floatValue / size.height.coerceAtLeast(1f) * 6f).coerceIn(-5f, 5f)
            }) { render(current, false) }
        }
        Text("上下滑动 · " + (index + 1) + " / " + cards.size,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BankFace(active: BankAccountBalance, onManage: (() -> Unit)?) {
    val palette = LiquidColors.of(MaterialTheme.colorScheme.background.luminance() < 0.5f)
    LiquidCard(
        Modifier.fillMaxSize().padding(horizontal = LiquidSpace.PagePadding), material = LiquidMaterial.Hero, size = LiquidSize.Lg,
        isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f,
        contentPadding = 16.dp,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BankBrandIcon(bankBrandFor(active.account), Modifier.size(32.dp), fallbackTint = palette.brand)
                Spacer(Modifier.width(10.dp))
                Text(active.account.bankName.ifBlank { "银行卡" }, style = LiquidType.CardTitle, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.CreditCard, contentDescription = "银行卡", tint = palette.brand)
        }
        Spacer(Modifier.height(12.dp))
        Text(active.account.name, style = LiquidType.Caption, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(active.account.currency + " " + FormatMoney(active.balance), style = LiquidType.DisplayL.tabularNumbers(), maxLines = 1)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (active.account.lastFour.isBlank()) "当前余额" else "•••• " + active.account.lastFour, style = LiquidType.Caption)
            if (onManage != null) TextButton(onClick = onManage) { Text("管理银行卡") }
        }
    }
}
/** 最多显示三张卡的轮廓，其余卡片通过翻动访问。 */
internal fun bankStackBackgroundLayers(total: Int): Int = (total - 1).coerceIn(0, 2)
