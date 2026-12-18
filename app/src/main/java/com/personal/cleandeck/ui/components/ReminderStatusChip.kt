package com.personal.cleandeck.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.cleandeck.core.theme.LocalCleanDeckSemanticColors
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.reminder.DueReminderStatus

@Composable
fun ReminderStatusChip(
    dueStatuses: List<DueReminderStatus>,
    onOpenTarget: (CleanupScope) -> Unit,
    onMarkCleaned: (CleanupScope) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeDue = dueStatuses.firstOrNull { it.isDue }
    AnimatedVisibility(
        visible = activeDue != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        if (activeDue != null) {
            val semantic = LocalCleanDeckSemanticColors.current
            val isOverdue = activeDue.overdueDays > 0
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                shape = CircleShape,
                color = if (isOverdue) semantic.deleteContainer else semantic.warningContainer,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isOverdue) semantic.delete.copy(alpha = 0.35f) else semantic.warning.copy(alpha = 0.35f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTarget(activeDue.state.scope) }
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (isOverdue) semantic.delete else semantic.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = activeDue.headlineText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isOverdue) semantic.onDeleteContainer else semantic.onWarningContainer
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = { onMarkCleaned(activeDue.state.scope) },
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Mark Cleaned")
                    }
                }
            }
        }
    }
}
