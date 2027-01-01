package com.revlog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.revlog.app.R
import com.revlog.app.domain.Due
import com.revlog.app.domain.Status
import com.revlog.app.text.describe

@Composable
fun SectionTitle(text: String) = Text(
    text, Modifier.padding(top = 28.dp, bottom = 10.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
)

/** A white card with rounded corners. */
@Composable
fun Tile(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(20.dp),
    content = content,
)

/** One row of a white rounded list. Only the first and last rows have round corners, so long lists stay lazy. */
@Composable
fun ListRow(
    index: Int,
    count: Int,
    title: String,
    detail: String,
    due: Due? = null,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    val top = if (index == 0) 22.dp else 0.dp
    val bottom = if (index == count - 1) 22.dp else 0.dp
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(MaterialTheme.colorScheme.surface)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (due != null) StatusText(due)
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (trailing != null) Text(trailing)
            Chevron()
        }
        if (index < count - 1) HorizontalDivider(Modifier.padding(start = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** The words carry the meaning; colour only adds emphasis. */
@Composable
fun StatusText(due: Due, modifier: Modifier = Modifier, align: TextAlign? = null) {
    val text = due.describe().joinToString(" · ")
    if (text.isNotEmpty()) Text(
        text, modifier, color = due.status.color(), style = MaterialTheme.typography.bodySmall, textAlign = align,
        fontWeight = if (due.status <= Status.DUE_SOON) FontWeight.SemiBold else FontWeight.Normal,
    )
}

@Composable
fun Chevron() = Icon(painterResource(R.drawable.ic_chevron), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Note(text: String) = Text(
    text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun Quiet(text: String) = Text(text, Modifier.padding(bottom = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
