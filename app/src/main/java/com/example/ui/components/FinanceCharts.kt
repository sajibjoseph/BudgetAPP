package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.loan.DebtComparisonReport
import com.example.ui.theme.CurrencyBodyStyle
import com.example.ui.theme.CurrencyTitleStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.CategorySpendingSlice
import com.example.ui.viewmodel.MonthlyCashFlowPoint
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDonutChart(
    slices: List<CategorySpendingSlice>,
    totalSpent: Double,
    selectedCategory: String?,
    masked: Boolean,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val palette = financeColors.chartPalette
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val sweepProgress by animateFloatAsState(
        targetValue = if (slices.isEmpty()) 0f else 1f,
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.85f),
        label = "donut_sweep"
    )

    val accessibilitySummary = if (slices.isEmpty()) {
        "No expenses recorded for this month."
    } else {
        "Monthly spending donut chart totaling ${FinanceFormatters.currency(totalSpent, masked)}. " +
            slices.take(4).joinToString(", ") {
                "${it.category} ${(it.percentage * 100).toInt()} percent"
            }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = accessibilitySummary },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(196.dp)) {
                val strokeWidth = 26.dp.toPx()
                val inset = strokeWidth / 2f + 6.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                var startAngle = -90f
                slices.forEachIndexed { index, slice ->
                    val color = palette[index % palette.size]
                    val isSelected = selectedCategory == slice.category
                    val alpha = if (selectedCategory == null || isSelected) 1f else 0.3f
                    val sweep = (slice.percentage * 360f * sweepProgress).coerceAtLeast(1.5f)
                    drawArc(
                        color = color.copy(alpha = alpha),
                        startAngle = startAngle,
                        sweepAngle = (sweep - 2f).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(
                            width = if (isSelected) strokeWidth + 6.dp.toPx() else strokeWidth,
                            cap = StrokeCap.Butt
                        )
                    )
                    startAngle += sweep
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val activeSlice = slices.firstOrNull { it.category == selectedCategory }
                Text(
                    text = activeSlice?.category ?: "Total Spent",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FinanceFormatters.currency(activeSlice?.amount ?: totalSpent, masked),
                    style = CurrencyTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (activeSlice != null) {
                    Text(
                        text = "${(activeSlice.percentage * 100).toInt()}% of month",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (slices.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                slices.forEachIndexed { index, slice ->
                    val dotColor = palette[index % palette.size]
                    val isSelected = selectedCategory == slice.category
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onSelectCategory(slice.category) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${slice.category} ${(slice.percentage * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthlyCashFlowBarChart(
    points: List<MonthlyCashFlowPoint>,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val maxVal = max(100.0, points.maxOfOrNull { max(it.income, it.expense) } ?: 100.0)

    val summaryDesc = "Six month cash flow bar chart comparing monthly income and spending."
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = summaryDesc }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = financeColors.income, label = "Income")
            LegendDot(color = financeColors.expense, label = "Spending")
            Spacer(Modifier.weight(1f))
            Text(
                text = "Max ${FinanceFormatters.compactCurrency(maxVal, masked)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
        ) {
            val h = size.height
            val w = size.width
            // Grid lines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            if (points.isEmpty()) return@Canvas
            val groupWidth = w / points.size
            val barWidth = (groupWidth * 0.28f).coerceIn(8.dp.toPx(), 18.dp.toPx())
            val gap = 4.dp.toPx()

            points.forEachIndexed { idx, pt ->
                val centerX = groupWidth * idx + groupWidth / 2f
                val incHeight = ((pt.income / maxVal).toFloat() * (h - 8.dp.toPx())).coerceAtLeast(if (pt.income > 0) 4.dp.toPx() else 0f)
                val expHeight = ((pt.expense / maxVal).toFloat() * (h - 8.dp.toPx())).coerceAtLeast(if (pt.expense > 0) 4.dp.toPx() else 0f)

                if (incHeight > 0f) {
                    drawRoundRect(
                        color = financeColors.income,
                        topLeft = Offset(centerX - barWidth - gap / 2f, h - incHeight),
                        size = Size(barWidth, incHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
                if (expHeight > 0f) {
                    drawRoundRect(
                        color = financeColors.expense,
                        topLeft = Offset(centerX + gap / 2f, h - expHeight),
                        size = Size(barWidth, expHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(
                    text = FinanceFormatters.shortMonthLabel(pt.year, pt.monthZeroBased),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun DebtForecastLineChart(
    report: DebtComparisonReport,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    val baselineColor = MaterialTheme.colorScheme.outline
    val snowballColor = MaterialTheme.colorScheme.tertiary
    val avalancheColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val maxBalance = max(100.0, report.totalStartingDebt)
    val maxMonths = max(
        1,
        maxOf(
            report.baseline.monthlyTotalBalances.size,
            report.snowball.monthlyTotalBalances.size,
            report.avalanche.monthlyTotalBalances.size
        ) - 1
    )

    val desc = "Long-term debt payoff forecast chart. Minimum payments take ${report.baseline.totalMonths} months, " +
        "Snowball takes ${report.snowball.totalMonths} months, and Avalanche takes ${report.avalanche.totalMonths} months."

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = desc }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = avalancheColor, label = "Avalanche")
            LegendDot(color = snowballColor, label = "Snowball")
            LegendDot(color = baselineColor, label = "Minimums")
        }
        Spacer(Modifier.height(12.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            val w = size.width
            val h = size.height
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }

            fun drawCurve(series: List<Double>, color: Color, strokeDp: Float) {
                if (series.size < 2) return
                val path = Path()
                series.forEachIndexed { monthIdx, bal ->
                    val x = (monthIdx.toFloat() / maxMonths.toFloat()) * w
                    val y = h - ((bal / maxBalance).toFloat().coerceIn(0f, 1f) * (h - 8.dp.toPx()))
                    if (monthIdx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = strokeDp.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            drawCurve(report.baseline.monthlyTotalBalances, baselineColor, 2.5f)
            drawCurve(report.snowball.monthlyTotalBalances, snowballColor, 3f)
            drawCurve(report.avalanche.monthlyTotalBalances, avalancheColor, 3.5f)
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "Start (${FinanceFormatters.compactCurrency(report.totalStartingDebt, masked)})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Month ${maxMonths / 2}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Month $maxMonths ($0)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PrincipalInterestSplitBar(
    principal: Double,
    totalInterest: Double,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    val total = max(1.0, principal + totalInterest)
    val principalFrac = (principal / total).toFloat().coerceIn(0.05f, 0.95f)
    val interestFrac = (1f - principalFrac).coerceAtLeast(0.05f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(8.dp))
        ) {
            Box(
                modifier = Modifier
                    .weight(principalFrac)
                    .height(14.dp)
                    .background(primaryColor)
            )
            Box(
                modifier = Modifier
                    .weight(interestFrac)
                    .height(14.dp)
                    .background(tertiaryColor)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(primaryColor))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Principal ${FinanceFormatters.currency(principal, masked)}",
                    style = CurrencyBodyStyle.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(tertiaryColor))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Interest ${FinanceFormatters.currency(totalInterest, masked)}",
                    style = CurrencyBodyStyle.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
