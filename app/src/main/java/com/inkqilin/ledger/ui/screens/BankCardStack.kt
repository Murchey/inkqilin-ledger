package com.inkqilin.ledger.ui.screens

import androidx.compose.animation.core.LinearOutSlowInEasing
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.data.BankAccountBalance
import com.inkqilin.ledger.ui.component.*
import com.inkqilin.ledger.ui.theme.*
import com.inkqilin.ledger.util.FormatMoney
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun BankCardStack(accounts: List<BankAccountBalance>, currencyCodes: List<String>, onManage: () -> Unit, currencyCard: @Composable (String) -> Unit) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val cards = currencyCodes.ifEmpty { listOf("") }.map { "currency:" + it } + accounts.map { "bank:" + it.account.id }
    val index = cards.indexOf(selectedId).coerceAtLeast(0)
    val scope = rememberCoroutineScope()
    // Pointer input survives card changes so a second drag can take over immediately.
    var progress by remember(cards) { mutableFloatStateOf(0f) }
    var direction by remember(cards) { mutableIntStateOf(1) }
    var dragging by remember(cards) { mutableStateOf(false) }
    var dragOffsetPx by remember(cards) { mutableFloatStateOf(0f) }
    var offsetBlend by remember(cards) { mutableFloatStateOf(0f) }
    var dragTilt by remember(cards) { mutableFloatStateOf(0f) }
    var settleJob by remember(cards) { mutableStateOf<Job?>(null) }
    var pendingCardId by remember(cards) { mutableStateOf<String?>(null) }
    DisposableEffect(cards) { onDispose { settleJob?.cancel() } }
    val moving = dragging || settleJob?.isActive == true
    val layers = bankStackBackgroundLayers(cards.size)
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    val layerStep = 34.dp * fontScale
    val faceHeight = 220.dp + 112.dp * (fontScale - 1f)
    val shape = RoundedCornerShape(28.dp)
    val palette = LiquidColors.of(MaterialTheme.colorScheme.background.luminance() < 0.5f)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val heightPx = with(density) { faceHeight.toPx() }
    val stepPx = with(density) { layerStep.toPx() }
    val baseIndex = if (moving && direction < 0) (index - 1 + cards.size) % cards.size else index
    val phase = if (moving && direction < 0) 1f - progress else progress
    fun settle(turn: Boolean, speed: Float = 0f) {
        settleJob?.cancel()
        val start = progress
        val turnDirection = direction
        val selectedIndex = cards.indexOf(selectedId).coerceAtLeast(0)
        val targetId = cards[(selectedIndex + turnDirection + cards.size) % cards.size]
        pendingCardId = if (turn) targetId else null
        val target = if (turn) 1f else 0f
        val distance = abs(target - start)
        val duration = if (turn) (260 + 220 * distance - 70 * speed.coerceIn(0f, 2f))
            .roundToInt().coerceIn(180, 480) else 200
        val heldDepth = if (direction > 0) 0 else 1
        val startPose = bankStackCardPose(heldDepth, cards.size, if (direction > 0) start else 1f - start)
        val correction = dragOffsetPx - (startPose.arcY * heightPx - startPose.depth * stepPx)
        // Freeze the release correction; let it decay while the card rejoins the arc.
        dragOffsetPx = correction * offsetBlend
        dragging = false
        settleJob = scope.launch {
            animate(0f, 1f, animationSpec = tween(duration, easing = LinearOutSlowInEasing)) { value, _ ->
                progress = start + (target - start) * value
                offsetBlend = 1f - value
            }
            if (turn) selectedId = targetId
            pendingCardId = null
            direction = 1
            progress = 0f
            dragOffsetPx = 0f
            offsetBlend = 0f
            dragTilt = 0f
            settleJob = null
        }
    }
    val render: @Composable (String, Boolean) -> Unit = { id, preview ->
        val account = accounts.firstOrNull { "bank:" + it.account.id == id }
        if (account == null) currencyCard(id.removePrefix("currency:")) else BankFace(account, if (preview) null else onManage)
    }
    Column(Modifier.zIndex(if (moving) 1f else 0f)) {
        Box(
            Modifier.fillMaxWidth().padding(top = layerStep * layers).height(faceHeight)
                .semantics {
                    stateDescription = "第 " + (index + 1) + " 张，共 " + cards.size + " 张"
                    customActions = listOf(
                        CustomAccessibilityAction("上一张卡片") { if (!moving && cards.size > 1) { direction = -1; settle(true) }; true },
                        CustomAccessibilityAction("下一张卡片") { if (!moving && cards.size > 1) { direction = 1; settle(true) }; true },
                    )
                }
                .pointerInput(cards, heightPx, stepPx) {
                    if (cards.size < 2) return@pointerInput
                    var distance = 0f
                    var originX = Float.NaN
                    var latestDirection = direction
                    val velocity = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            // Finish the preceding turn before the new finger takes control.
                            settleJob?.cancel()
                            pendingCardId?.let { selectedId = it }
                            pendingCardId = null
                            settleJob = null
                            progress = 0f
                            dragOffsetPx = 0f
                            offsetBlend = 0f
                            dragTilt = 0f
                            dragging = false
                            distance = 0f
                            originX = offset.x
                            latestDirection = direction
                            velocity.resetTracking()
                        },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            velocity.addPosition(change.uptimeMillis, change.position)
                            if (originX.isNaN()) originX = change.position.x
                            distance += amount
                            val nextDirection = if (distance < 0f) 1 else -1
                            direction = nextDirection
                            latestDirection = direction
                            val limit = size.height * 0.9f
                            val raw = abs(distance)
                            val overshoot = (raw - limit).coerceAtLeast(0f)
                            val held = if (raw <= limit) raw else limit + overshoot * 0.35f
                            dragOffsetPx = if (distance < 0f) -held else held
                            dragTilt = ((change.position.x - originX) / size.width * 12f).coerceIn(-6f, 6f)
                            offsetBlend = 1f
                            dragging = true
                            progress = 0.48f * (held / limit).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val speed = -latestDirection * velocity.calculateVelocity().y / size.height
                            val fraction = abs(distance) / size.height
                            if (dragging) settle(fraction >= 0.23f || (fraction >= 0.06f && speed >= 1.2f), speed)
                        },
                        onDragCancel = { if (dragging) settle(false) },
                    )
                }
        ) {
            // Render only the visible cards and the next card entering the back of the stack.
            val visibleDepth = if (moving) minOf(cards.lastIndex, layers + 1) else layers
            (visibleDepth downTo 0).forEach { depth ->
                val id = cards[(baseIndex + depth) % cards.size]
                val pose = bankStackCardPose(depth, cards.size, phase)
                val account = accounts.firstOrNull { "bank:" + it.account.id == id }
                val fullFace = when (depth) {
                    0 -> 1f - ((phase - 0.5f) * 2f).coerceIn(0f, 1f)
                    1 -> if (moving) phase else 0f
                    else -> 0f
                }
                key(id) {
                    Box(
                        Modifier.matchParentSize().zIndex(pose.z)
                            .graphicsLayer {
                                translationX = pose.arcX * size.width
                                val pathY = pose.arcY * heightPx - pose.depth * stepPx
                                val held = depth == if (direction > 0) 0 else 1
                                translationY = when {
                                    !held || !moving -> pathY
                                    dragging -> dragOffsetPx
                                    else -> pathY + dragOffsetPx * offsetBlend
                                }
                                scaleX = 1f - pose.depth.coerceAtMost(3f) * 0.025f
                                scaleY = scaleX
                                rotationZ = pose.rotation + if (held && moving) dragTilt * offsetBlend else 0f
                                alpha = pose.alpha
                            }.testTag("bank-stack-card-" + depth)
                    ) {
                        if (fullFace > 0f) {
                            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fullFace }
                                .then(if (moving || depth != 0) Modifier.clearAndSetSemantics {} else Modifier)) {
                                render(id, moving || depth != 0)
                            }
                        }
                        if (fullFace < 1f) {
                            Box(
                                Modifier.fillMaxSize().padding(horizontal = LiquidSpace.PagePadding)
                                    .graphicsLayer { alpha = 1f - fullFace }
                                    .clip(shape).background(palette.cardHero)
                                    .border(1.dp, palette.borderThinStrong, shape)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().height(layerStep).padding(horizontal = 18.dp)
                                        .testTag("bank-stack-header-" + depth).clearAndSetSemantics {},
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (account != null) BankBrandIcon(bankBrandFor(account.account), Modifier.size(24.dp))
                                    else Icon(Icons.Default.CurrencyExchange, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
                                    Text(account?.account?.bankName?.ifBlank { account.account.name }
                                        ?: id.removePrefix("currency:").ifBlank { "币种总览" },
                                        style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("上下滑动 · " + (index + 1) + " / " + cards.size,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            style = LiquidType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal data class BankStackCardPose(
    val depth: Float, val arcX: Float = 0f, val arcY: Float = 0f,
    val rotation: Float = 0f, val z: Float, val alpha: Float = 1f,
)

/** Fixed exit-and-return path. The card changes depth only while clear of the stack. */
internal fun bankStackCardPose(depth: Int, total: Int, progress: Float): BankStackCardPose {
    val phase = progress.coerceIn(0f, 1f)
    if (depth > 0) {
        val position = depth - phase
        return BankStackCardPose(depth = position, z = -position,
            alpha = ((3f - position) * 2f).coerceIn(0f, 1f))
    }
    val returning = phase >= 0.5f
    val leg = if (returning) (phase - 0.5f) * 2f else phase * 2f
    val eased = leg * leg * (3f - 2f * leg)
    val excursion = if (returning) 1f - eased else eased
    val bottom = (total - 1).coerceAtMost(3).toFloat()
    return BankStackCardPose(
        depth = if (returning) bottom * eased else 0f,
        arcX = 0.13f * excursion + if (returning) 0.28f * eased * excursion else 0f,
        arcY = -1.14f * excursion,
        rotation = 9f * excursion,
        z = if (returning) -total.toFloat() else 1f,
        alpha = if (returning) ((3f - bottom * eased) * 2f).coerceIn(0f, 1f) else 1f,
    )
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
