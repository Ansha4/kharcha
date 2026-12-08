package com.kharcha.app.ui

import android.app.DatePickerDialog
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kharcha.app.Popup
import com.kharcha.app.data.Category
import com.kharcha.app.data.Db
import com.kharcha.app.data.Txn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------- formatting ----------------

object Fmt {
    private val inr = android.icu.text.NumberFormat.getCurrencyInstance(android.icu.util.ULocale("en_IN"))

    fun money(v: Double): String = synchronized(inr) {
        val digits = if (v % 1.0 == 0.0) 0 else 2
        inr.minimumFractionDigits = digits
        inr.maximumFractionDigits = digits
        inr.format(v)
    }

    fun short(v: Double): String = when {
        v >= 100_000 -> String.format(Locale.US, "₹%.1fL", v / 100_000)
        v >= 1_000 -> String.format(Locale.US, "₹%.1fk", v / 1_000)
        else -> String.format(Locale.US, "₹%.0f", v)
    }

    fun input(v: Double): String =
        if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.US, "%.2f", v)

    val monthYear: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
    val dayHeader: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
    val time: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    val shortMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
    val dayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
}

fun Long.toLocal(): LocalDateTime = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime()

fun LocalDateTime.toMillis(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** [start, end) of a month in epoch millis. */
fun YearMonth.range(): Pair<Long, Long> =
    atDay(1).atStartOfDay().toMillis() to plusMonths(1).atDay(1).atStartOfDay().toMillis()

val UNCATEGORISED = Category("Uncategorised", "❔", 0xFF9E9E9E)

fun Map<String, Category>.of(name: String?): Category = name?.let { this[it] } ?: UNCATEGORISED

// ---------------- theme ----------------

@Composable
fun KharchaTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Color(0xFF81C784))
        else -> lightColorScheme(primary = Color(0xFF2E7D32))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

// ---------------- data loading ----------------

/** Runs [query] off the main thread and re-runs it whenever data changes or [keys] change. */
@Composable
fun <T> rememberQuery(vararg keys: Any?, query: (Db) -> T): T? {
    val ctx = LocalContext.current
    val tick by Db.changes.collectAsState()
    val latestQuery by rememberUpdatedState(query)
    var value by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(tick, *keys) {
        value = withContext(Dispatchers.IO) { latestQuery(Db.get(ctx)) }
    }
    return value
}

// ---------------- small components ----------------

@Composable
fun MonthBar(month: YearMonth, onChange: (YearMonth) -> Unit) {
    val canGoNext = month < YearMonth.now()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Text(
            month.format(Fmt.monthYear),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        IconButton(onClick = { onChange(month.plusMonths(1)) }, enabled = canGoNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
        }
    }
}

@Composable
fun CategoryDot(c: Category, size: Dp = 40.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(c.color).copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(c.emoji, fontSize = (size.value * 0.45f).sp)
    }
}

@Composable
fun Pill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = if (selected || highlighted) BorderStroke(1.5.dp, accent) else null,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
fun CategoryPill(c: Category, selected: Boolean, suggested: Boolean = false, onClick: () -> Unit) {
    Pill(
        text = "${c.emoji}  ${c.name}" + if (suggested && !selected) "  ★" else "",
        selected = selected,
        accent = Color(c.color),
        onClick = onClick,
        highlighted = suggested,
    )
}

@Composable
fun SectionCard(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

// ---------------- add / edit dialog ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTxnDialog(initial: Txn?, cats: List<Category>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    var amount by remember { mutableStateOf(initial?.let { Fmt.input(it.amount) } ?: "") }
    var payee by remember { mutableStateOf(initial?.payee ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var category by remember { mutableStateOf(initial?.category) }
    var ts by remember { mutableLongStateOf(initial?.ts ?: System.currentTimeMillis()) }
    val parsedAmount = amount.replace(",", "").toDoubleOrNull()
    val canSave = parsedAmount != null && parsedAmount > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add expense" else "Edit payment") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = payee,
                    onValueChange = { payee = it },
                    label = { Text("Paid to") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val dt = ts.toLocal()
                TextButton(onClick = {
                    DatePickerDialog(ctx, { _, y, m, d ->
                        ts = LocalDateTime.of(LocalDate.of(y, m + 1, d), dt.toLocalTime()).toMillis()
                    }, dt.year, dt.monthValue - 1, dt.dayOfMonth).show()
                }) {
                    Text("📅  " + dt.format(Fmt.dayHeader) + ", " + dt.format(Fmt.time))
                }
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cats.forEach { c -> CategoryPill(c, selected = category == c.name) { category = c.name } }
                }
                if (initial != null && initial.source.isNotBlank()) {
                    Text(
                        "Detected from ${initial.source}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                val t = Txn(
                    id = initial?.id ?: 0,
                    amount = parsedAmount ?: 0.0,
                    category = category,
                    payee = payee.trim(),
                    note = note.trim(),
                    source = initial?.source ?: "Manual",
                    ts = ts,
                )
                if (initial == null) db.insert(t) else {
                    db.update(t)
                    if (category != null) Popup.cancel(ctx, t.id)
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = {
                        db.delete(initial.id)
                        Popup.cancel(ctx, initial.id)
                        onDismiss()
                    }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.width(4.dp))
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
