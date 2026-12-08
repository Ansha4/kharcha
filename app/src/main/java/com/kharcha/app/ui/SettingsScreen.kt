package com.kharcha.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kharcha.app.Perms
import com.kharcha.app.Popup
import com.kharcha.app.Prefs
import com.kharcha.app.data.Category
import com.kharcha.app.data.Db
import com.kharcha.app.data.Txn
import java.time.LocalDate

@Composable
fun SettingsScreen(resumeTick: Int) {
    val ctx = LocalContext.current
    val listenerOk = remember(resumeTick) { Perms.listener(ctx) }
    val overlayOk = remember(resumeTick) { Perms.overlay(ctx) }
    var notifOk by remember(resumeTick) { mutableStateOf(Perms.notifications(ctx)) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifOk = it }
    var listenAll by remember { mutableStateOf(Prefs.listenAll(ctx)) }
    val cats = rememberQuery { it.categories() }.orEmpty()
    var addingCategory by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) exportCsv(ctx, uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            SectionCard("Setup") {
                SetupRow(
                    "1. Notification access",
                    "Lets Kharcha read GPay, BHIM, PhonePe and bank SMS alerts to spot payments.",
                    listenerOk,
                ) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                SetupRow(
                    "2. Display over other apps",
                    "Lets the “what was this for?” popup show right after you pay.",
                    overlayOk,
                ) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                }
                SetupRow(
                    "3. Notifications",
                    "Backup prompt with one-tap category buttons.",
                    notifOk,
                ) {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                Text(
                    "Seeing “Restricted setting”? Open App info → ⋮ (top right) → Allow restricted settings, then come back.\n\n" +
                        "On Xiaomi, Oppo, Vivo, Realme or Samsung, also set Battery to “Unrestricted” (and Autostart on, if shown) so detection keeps running.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }) { Text("Open App info") }
            }
        }

        item {
            SectionCard("Detection") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Watch every app", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Off: only UPI apps and SMS apps. On: any app that posts a “₹… debited/paid” alert (catches bank apps too, may need the odd “Not a payment” tap).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = listenAll, onCheckedChange = { listenAll = it; Prefs.setListenAll(ctx, it) })
                }
                Button(onClick = {
                    val db = Db.get(ctx)
                    val t = Txn(amount = 99.0, category = null, payee = "Test Merchant", source = "Test", ts = System.currentTimeMillis())
                    val id = db.insert(t)
                    Popup.show(ctx, t.copy(id = id))
                    if (!Perms.overlay(ctx)) {
                        Toast.makeText(ctx, "Popup needs “Display over other apps”. Check your notifications.", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Try the popup (₹99 test)") }
            }
        }

        item {
            SectionCard("Categories") {
                cats.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryDot(c, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        IconButton(onClick = { deleting = c }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${c.name}")
                        }
                    }
                }
                TextButton(onClick = { addingCategory = true }) { Text("+ Add category") }
            }
        }

        item {
            SectionCard("Your data") {
                Text(
                    "Everything is stored only on this phone. Nothing is uploaded anywhere.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { exporter.launch("kharcha-${LocalDate.now()}.csv") }) { Text("Export all to CSV") }
            }
        }
    }

    if (addingCategory) AddCategoryDialog { addingCategory = false }

    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${c.name}?") },
            text = { Text("Payments in this category will move to “To sort”.") },
            confirmButton = {
                TextButton(onClick = { Db.get(ctx).deleteCategory(c.name); deleting = null }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SetupRow(title: String, desc: String, ok: Boolean, onFix: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✅" else "⚠️", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!ok) {
            Spacer(Modifier.width(8.dp))
            Button(onClick = onFix) { Text("Allow") }
        }
    }
}

@Composable
private fun AddCategoryDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(20) },
                    label = { Text("Name (e.g. Rapido, Rent, Gym)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = emoji, onValueChange = { emoji = it.take(4) },
                    label = { Text("Emoji (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                Db.get(ctx).addCategory(name.trim(), emoji.trim().ifBlank { "🏷️" })
                onDismiss()
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun exportCsv(ctx: Context, uri: Uri) {
    fun esc(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    try {
        val txns = Db.get(ctx).all()
        ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { w ->
            w.write("date,time,amount,category,paid_to,note,source\n")
            txns.forEach { t ->
                val dt = t.ts.toLocal()
                w.write(
                    listOf(
                        dt.toLocalDate().toString(),
                        dt.toLocalTime().withNano(0).toString(),
                        Fmt.input(t.amount),
                        t.category ?: "",
                        t.payee,
                        t.note,
                        t.source,
                    ).joinToString(",") { esc(it) } + "\n"
                )
            }
        }
        Toast.makeText(ctx, "Exported ${txns.size} payments", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
