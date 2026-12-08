package com.kharcha.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kharcha.app.data.Category
import com.kharcha.app.data.Txn
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private data class OverviewData(
    val txns: List<Txn>,
    val prevTotal: Double,
    val trend: List<Pair<YearMonth, Double>>,
    val cats: List<Category>,
)

private data class CatSpend(val cat: Category, val amount: Double, val count: Int)
private data class PayeeSpend(val name: String, val amount: Double, val count: Int)

private class Stats(month: YearMonth, d: OverviewData) {
    val total = d.txns.sumOf { it.amount }
    val count = d.txns.size
    private val catMap = d.cats.associateBy { it.name }

    val byCategory: List<CatSpend> = d.txns
        .groupBy { catMap.of(it.category) }
        .map { (c, list) -> CatSpend(c, list.sumOf { it.amount }, list.size) }
        .sortedByDescending { it.amount }

    val uncategorised = d.txns.count { it.category == null || it.category !in catMap }

    val daily: List<Double> = DoubleArray(month.lengthOfMonth()).also { arr ->
        d.txns.forEach { arr[it.ts.toLocal().dayOfMonth - 1] += it.amount }
    }.toList()

    val isCurrent = month == YearMonth.now()
    private val daysCounted = if (isCurrent) LocalDate.now().dayOfMonth else month.lengthOfMonth()
    val perDay = if (daysCounted > 0) total / daysCounted else 0.0
    val projected: Double? = if (isCurrent && count > 0) perDay * month.lengthOfMonth() else null
    val changePct: Double? = if (d.prevTotal > 0) (total - d.prevTotal) / d.prevTotal * 100 else null

    val biggestDayIndex: Int? = daily.indices.maxByOrNull { daily[it] }?.takeIf { daily[it] > 0 }

    val topPayees: List<PayeeSpend> = d.txns
        .filter { it.payee.isNotBlank() }
        .groupBy { it.payee.lowercase() }
        .map { (_, list) -> PayeeSpend(list.first().payee, list.sumOf { it.amount }, list.size) }
        .sortedByDescending { it.amount }
        .take(5)
}

@Composable
fun OverviewScreen(
    month: YearMonth,
    onMonth: (YearMonth) -> Unit,
    setupOk: Boolean,
    onFixSetup: () -> Unit,
    onSeeUncategorised: () -> Unit,
) {
    val data = rememberQuery(month) { db ->
        val (from, to) = month.range()
        val (pFrom, pTo) = month.minusMonths(1).range()
        OverviewData(
            txns = db.between(from, to),
            prevTotal = db.total(pFrom, pTo),
            trend = (5 downTo 0).map { back ->
                val m = month.minusMonths(back.toLong())
                val (a, b) = m.range()
                m to db.total(a, b)
            },
            cats = db.categories(),
        )
    }
    val stats = remember(data) { data?.let { Stats(month, it) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { MonthBar(month, onMonth) }

        if (!setupOk) item { SetupBanner(onFixSetup) }

        if (data == null || stats == null) return@LazyColumn

        item { SummaryCard(month, stats, data.prevTotal) }

        if (stats.uncategorised > 0) {
            item {
                Card(
                    onClick = onSeeUncategorised,
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "❔  ${stats.uncategorised} payment${if (stats.uncategorised > 1) "s" else ""} need a category → tap to sort",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }

        if (stats.count == 0) {
            item {
                SectionCard(null) {
                    Text("No payments in ${month.format(Fmt.monthYear)} yet.", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Pay with GPay, BHIM or any UPI app and the popup will ask what it was for. " +
                            "For cash, use + on the Payments tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item { CategoryCard(stats) }
            item { InsightsCard(stats) }
            item { DailyCard(month, stats) }
            if (stats.topPayees.isNotEmpty()) item { PayeesCard(stats) }
        }

        item { TrendCard(month, data.trend) }
    }
}

@Composable
private fun SetupBanner(onFix: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Finish setup so payments get detected automatically.",
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = onFix) { Text("Set up") }
        }
    }
}

@Composable
private fun SummaryCard(month: YearMonth, s: Stats, prevTotal: Double) {
    SectionCard(null) {
        Text(
            "Spent in ${month.format(Fmt.shortMonth)}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(Fmt.money(s.total), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            MiniStat("Payments", s.count.toString())
            MiniStat("Per day", Fmt.money(Math.round(s.perDay).toDouble()))
            s.projected?.let { MiniStat("On pace for", Fmt.short(it)) }
        }
        s.changePct?.let { pct ->
            val up = pct >= 0
            val color = if (up) Color(0xFFE53935) else Color(0xFF43A047)
            Text(
                "${if (up) "▲" else "▼"} ${abs(pct).toInt()}% vs ${month.minusMonths(1).format(Fmt.shortMonth)} (${Fmt.money(prevTotal)})",
                color = color,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CategoryCard(s: Stats) {
    SectionCard("Where it went") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Donut(
                slices = s.byCategory.map { Color(it.cat.color) to it.amount },
                centerTop = Fmt.short(s.total),
                centerBottom = "${s.byCategory.size} categories",
            )
        }
        s.byCategory.forEach { cs ->
            val pct = if (s.total > 0) cs.amount / s.total else 0.0
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryDot(cs.cat, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(cs.cat.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(Fmt.money(cs.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            Modifier.fillMaxWidth(pct.toFloat().coerceIn(0.01f, 1f)).height(6.dp)
                                .clip(RoundedCornerShape(3.dp)).background(Color(cs.cat.color))
                        )
                    }
                    Text(
                        "${(pct * 100).toInt()}% · ${cs.count} payment${if (cs.count > 1) "s" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun InsightsCard(s: Stats) {
    val lines = buildList {
        s.byCategory.firstOrNull { it.cat.name != UNCATEGORISED.name }?.let {
            add("${it.cat.emoji} ${it.cat.name} is your biggest spend: ${(it.amount / s.total * 100).toInt()}% of the month.")
        }
        s.topPayees.firstOrNull()?.let {
            add("🏪 Most money went to ${it.name}: ${Fmt.money(it.amount)} across ${it.count} payment${if (it.count > 1) "s" else ""}.")
        }
        s.biggestDayIndex?.let { i ->
            add("📈 Heaviest day was the ${ordinal(i + 1)}, with ${Fmt.money(s.daily[i])}.")
        }
        if (s.count >= 5) {
            val avg = s.total / s.count
            add("🧾 Average payment: ${Fmt.money(Math.round(avg).toDouble())}.")
        }
    }
    if (lines.isEmpty()) return
    SectionCard("Quick insights") {
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

private fun ordinal(n: Int): String {
    val suffix = if (n in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

@Composable
private fun DailyCard(month: YearMonth, s: Stats) {
    SectionCard("Daily spend") {
        val days = s.daily.size
        BarChart(
            values = s.daily,
            labels = List(days) { i -> val d = i + 1; if (d == 1 || d % 5 == 0) d.toString() else "" },
            color = MaterialTheme.colorScheme.primary,
            highlight = if (s.isCurrent) LocalDate.now().dayOfMonth - 1 else null,
        )
        s.biggestDayIndex?.let { i ->
            Text(
                "Biggest day: ${month.atDay(i + 1).format(Fmt.dayMonth)} · ${Fmt.money(s.daily[i])}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PayeesCard(s: Stats) {
    SectionCard("Top places") {
        s.topPayees.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(24.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.count} payment${if (p.count > 1) "s" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(Fmt.money(p.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TrendCard(month: YearMonth, trend: List<Pair<YearMonth, Double>>) {
    SectionCard("Last 6 months") {
        BarChart(
            values = trend.map { it.second },
            labels = trend.map { it.first.format(Fmt.shortMonth) },
            valueLabels = trend.map { Fmt.short(it.second) },
            color = MaterialTheme.colorScheme.primary,
            highlight = trend.indexOfFirst { it.first == month },
            height = 170.dp,
        )
        val withData = trend.filter { it.second > 0 }
        if (withData.size >= 2) {
            val avg = withData.sumOf { it.second } / withData.size
            Text(
                "Monthly average: ${Fmt.money(Math.round(avg).toDouble())}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
