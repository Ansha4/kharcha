package com.kharcha.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kharcha.app.data.Category
import com.kharcha.app.data.Txn
import java.time.YearMonth

private const val ALL = "__all"
private const val UNCAT = "__uncat"

@Composable
fun TransactionsScreen(month: YearMonth, onMonth: (YearMonth) -> Unit, startWithUncategorised: Boolean) {
    val data = rememberQuery(month) { db ->
        val (from, to) = month.range()
        db.between(from, to) to db.categories()
    }
    var filter by remember(startWithUncategorised) { mutableStateOf(if (startWithUncategorised) UNCAT else ALL) }
    var editing by remember { mutableStateOf<Txn?>(null) }
    var adding by remember { mutableStateOf(false) }

    val txns = data?.first.orEmpty()
    val cats = data?.second.orEmpty()
    val catMap = remember(cats) { cats.associateBy { it.name } }

    val shown = when (filter) {
        ALL -> txns
        UNCAT -> txns.filter { it.category == null || it.category !in catMap }
        else -> txns.filter { it.category == filter }
    }
    val byDay = shown.groupBy { it.ts.toLocal().toLocalDate() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        ) {
            item { MonthBar(month, onMonth) }

            item {
                val uncatCount = txns.count { it.category == null || it.category !in catMap }
                val pills = buildList {
                    add(Triple(ALL, "All · ${Fmt.short(txns.sumOf { it.amount })}", MaterialTheme.colorScheme.primary))
                    if (uncatCount > 0) add(Triple(UNCAT, "❔ To sort · $uncatCount", Color(UNCATEGORISED.color)))
                    cats.forEach { c ->
                        val sum = txns.filter { it.category == c.name }.sumOf { it.amount }
                        if (sum > 0) add(Triple(c.name, "${c.emoji} ${c.name} · ${Fmt.short(sum)}", Color(c.color)))
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(pills, key = { it.first }) { (k, label, color) ->
                        Pill(label, selected = filter == k, accent = color, onClick = { filter = k })
                    }
                }
            }

            if (data != null && shown.isEmpty()) {
                item {
                    Text(
                        if (filter == UNCAT) "All sorted 🎉" else "Nothing here yet.",
                        modifier = Modifier.padding(vertical = 32.dp).fillMaxWidth(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }

            byDay.forEach { (day, list) ->
                item(key = "h$day") {
                    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)) {
                        Text(
                            day.format(Fmt.dayHeader),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            Fmt.money(list.sumOf { it.amount }),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.id }) { t ->
                    TxnRow(t, catMap.of(t.category)) { editing = t }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { adding = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text("Add") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (adding) EditTxnDialog(null, cats) { adding = false }
    editing?.let { t -> key(t.id) { EditTxnDialog(t, cats) { editing = null } } }
}

@Composable
private fun TxnRow(t: Txn, c: Category, onClick: () -> Unit) {
    val needsCategory = c.name == UNCATEGORISED.name
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryDot(c)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.payee.ifBlank { c.name },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                add(t.ts.toLocal().format(Fmt.time))
                add(t.source)
                if (!needsCategory && t.payee.isNotBlank()) add(c.name)
                if (t.note.isNotBlank()) add(t.note)
            }.joinToString(" · ")
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (needsCategory) {
                Text("Tap to pick a category", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(Fmt.money(t.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}
