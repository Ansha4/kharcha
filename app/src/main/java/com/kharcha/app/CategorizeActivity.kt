package com.kharcha.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kharcha.app.data.Category
import com.kharcha.app.data.Db
import com.kharcha.app.data.Txn
import com.kharcha.app.ui.CategoryPill
import com.kharcha.app.ui.Fmt
import com.kharcha.app.ui.KharchaTheme

/** The popup: "₹50 to Rapido — what was it for?" */
class CategorizeActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ID = "txn_id"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_ID, -1)
        val db = Db.get(this)
        val txn = db.get(id)
        if (txn == null) {
            finish()
            return
        }
        val cats = db.categories()
        val suggested = db.lastCategoryForPayee(txn.payee, txn.id)

        setContent {
            KharchaTheme {
                CategorizeSheet(
                    txn = txn,
                    cats = cats,
                    suggested = suggested,
                    onSave = { updated ->
                        db.update(updated)
                        Popup.cancel(this, txn.id)
                        finish()
                    },
                    onNotPayment = {
                        db.delete(txn.id)
                        Popup.cancel(this, txn.id)
                        finish()
                    },
                    onLater = { finish() },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategorizeSheet(
    txn: Txn,
    cats: List<Category>,
    suggested: String?,
    onSave: (Txn) -> Unit,
    onNotPayment: () -> Unit,
    onLater: () -> Unit,
) {
    var amount by remember { mutableStateOf(Fmt.input(txn.amount)) }
    var payee by remember { mutableStateOf(txn.payee) }
    var note by remember { mutableStateOf("") }
    val parsed = amount.replace(",", "").toDoubleOrNull()

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onLater),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    "New payment · ${txn.source}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("₹ Amount") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.42f),
                    )
                    OutlinedTextField(
                        value = payee,
                        onValueChange = { payee = it },
                        label = { Text("Paid to") },
                        singleLine = true,
                        modifier = Modifier.weight(0.58f),
                    )
                }
                Text("What was this for?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    cats.forEach { c ->
                        CategoryPill(c, selected = false, suggested = c.name == suggested) {
                            if (parsed != null && parsed > 0) {
                                onSave(txn.copy(amount = parsed, payee = payee.trim(), note = note.trim(), category = c.name))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onNotPayment) {
                        Text("Not a payment", color = MaterialTheme.colorScheme.error)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onLater) { Text("Later") }
                }
            }
        }
    }
}
