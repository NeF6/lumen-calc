package com.lumen.calc

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Red-text confirmation before destructive actions. */
@Composable
internal fun DeleteConfirmDialog(
    lang: Lang,
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        shape = RoundedCornerShape(tokens.large),
        title = { Text(title, color = cs.error) },
        text = { Text(message, color = cs.error, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(tr(lang, "Delete", "删除"), color = cs.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr(lang, "Cancel", "取消")) }
        },
    )
}

/** Small floating toast with an Undo action (caller keeps it visible for ~10s). */
@Composable
internal fun UndoToast(
    message: String,
    lang: Lang,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(tokens.card),
        color = cs.inverseSurface,
        contentColor = cs.inverseOnSurface,
        shadowElevation = 8.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = cs.inverseOnSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(6.dp))
            TextButton(onClick = onUndo) {
                Text(tr(lang, "Undo", "撤回"), color = cs.inversePrimary, style = MaterialTheme.typography.labelLarge)
            }
            TextButton(onClick = onDismiss) {
                Text("×", color = cs.inverseOnSurface)
            }
        }
    }
}

/** Circular pencil/undo style button used by the scratchpad header. */
@Composable
internal fun HistoryIconButton(
    enabled: Boolean,
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (enabled) cs.surface else cs.surfaceVariant.copy(alpha = 0.35f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            tint = if (enabled) cs.onSurface else cs.outlineVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
