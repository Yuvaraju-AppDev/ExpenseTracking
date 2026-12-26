package com.example.expensetracking.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.expensetracking.core.model.Transaction
import com.example.expensetracking.core.model.TransactionKind
import com.example.expensetracking.core.ui.format.DateFormatter

@Composable
fun TransactionRow(
    transaction: Transaction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showDate: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val isTransfer = transaction.kind == TransactionKind.TRANSFER
        val route = if (isTransfer) "${transaction.account.displayName} → ${transaction.toAccount?.displayName ?: "?"}" else null
        EmojiBadge(
            emoji = transaction.category.emoji,
            tint = categoryTint(transaction.category.colorArgb),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = transaction.note.ifBlank { route ?: transaction.category.name },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                when {
                    isTransfer -> add(if (transaction.note.isNotBlank()) "Transfer · $route" else "Transfer")
                    transaction.isRefund -> add("Refund · ${transaction.category.name}")
                    transaction.note.isNotBlank() -> add(transaction.category.name)
                }
                if (!isTransfer) add(transaction.account.displayName)
                if (showDate) add(DateFormatter.relativeDay(transaction.date))
            }.joinToString(" · ")
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AmountText(amount = transaction.amount, kind = transaction.kind)
    }
}
