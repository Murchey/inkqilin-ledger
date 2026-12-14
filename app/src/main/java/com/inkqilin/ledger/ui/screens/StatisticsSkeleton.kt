package com.inkqilin.ledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.inkqilin.ledger.ui.motion.LocalShimmerProgress
import com.inkqilin.ledger.ui.motion.rememberShimmerProgress
import com.inkqilin.ledger.ui.motion.shimmer
import com.inkqilin.ledger.ui.theme.Corners
import com.inkqilin.ledger.ui.theme.InkQilinLedgerTheme
import com.inkqilin.ledger.ui.theme.Space

/**
 * 统计页首屏骨架。
 *
 * 结构与真实页面一致：筛选卡（时间 + 账户范围）→ 总额主卡 → 图表卡 → 分类排行卡。
 * [TransactionViewModel.dataLoaded] 为 false 时整页只渲染骨架，
 * 聚合与列表构建整体后移一帧，避免「空列表 → 满列表」闪断。
 */
@Composable
internal fun StatisticsLoadingSkeleton(modifier: Modifier = Modifier, isAnimating: Boolean = true) {
    val progress = rememberShimmerProgress(enabled = isAnimating)
    CompositionLocalProvider(LocalShimmerProgress provides progress) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(top = Space.Sm)
        ) {
            // 筛选卡：时间分段 + 账户范围
            SkeletonCard(modifier = Modifier.height(132.dp))
            Spacer(Modifier.height(Space.Md))

            // 总额主卡
            SkeletonCard(modifier = Modifier.height(196.dp))
            Spacer(Modifier.height(Space.Xxl))

            // 图表卡
            SkeletonCard(modifier = Modifier.height(228.dp))
            Spacer(Modifier.height(Space.Xxl))

            // 分类排行卡
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Space.Xl)
                    .height(240.dp)
                    .clip(Corners.Lg)
                    .background(skeletonBase())
                    .shimmer()
            )
        }
    }
}

/** 搜索 / 分类明细等列表页的首屏骨架：只铺列表项，标题区由页面自己渲染。 */
@Composable
internal fun TransactionListSkeleton(
    itemCount: Int = 6,
    modifier: Modifier = Modifier
) {
    val progress = rememberShimmerProgress()
    CompositionLocalProvider(LocalShimmerProgress provides progress) {
        Column(modifier = modifier.fillMaxSize()) {
            repeat(itemCount) {
                TransactionItemSkeleton()
            }
        }
    }
}

@Composable
private fun skeletonBase(): Color =
    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)

@Composable
private fun SkeletonCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Space.Xl)
            .clip(Corners.Lg)
            .background(skeletonBase())
            .shimmer()
    )
}

@Suppress("unused")
@Composable
private fun SkeletonBlock(modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .clip(shape)
            .background(skeletonBase())
            .shimmer()
    )
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun StatisticsLoadingSkeletonPreview() {
    InkQilinLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            StatisticsLoadingSkeleton()
        }
    }
}

@Preview(showBackground = true, heightDp = 600)
@Composable
private fun TransactionListSkeletonPreview() {
    InkQilinLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            TransactionListSkeleton(itemCount = 5)
        }
    }
}
