package com.tinoxd.musicpersona.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.tinoxd.musicpersona.ui.theme.PersonaColors

/** Artwork with a graceful gradient placeholder when there is no image. */
@Composable
fun Artwork(
    model: Any?,
    modifier: Modifier = Modifier,
    cornerRadius: Int = 12,
    contentDescription: String? = null
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    Box(
        modifier
            .clip(shape)
            .background(placeholderBrush(), shape)
            .border(1.dp, Color.White.copy(alpha = 0.06f), shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.MusicOff,
            contentDescription = null,
            tint = PersonaColors.Accent.copy(alpha = 0.55f),
            modifier = Modifier.size(22.dp)
        )
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        }
    }
}

fun placeholderBrush(): Brush = Brush.linearGradient(
    colors = listOf(PersonaColors.SurfaceHigh, PersonaColors.GradientTop)
)

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = PersonaColors.Ink,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(action, color = PersonaColors.Accent, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun LoadingState(label: String = "Memuat…", modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = PersonaColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(14.dp))
            Text(label, color = PersonaColors.InkMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    icon: ImageVector = Icons.Default.MusicOff,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).background(PersonaColors.SurfaceHigh, CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, tint = PersonaColors.Accent, modifier = Modifier.size(30.dp)) }
            Spacer(Modifier.height(18.dp))
            Text(title, color = PersonaColors.Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                message,
                color = PersonaColors.InkMuted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp)
                ) { Text(actionLabel) }
            }
        }
    }
}

@Composable
fun ErrorState(
    title: String,
    message: String,
    hint: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .background(PersonaColors.Surface, RoundedCornerShape(20.dp))
                .border(1.dp, PersonaColors.Coral.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                .padding(24.dp)
        ) {
            Icon(Icons.Default.CloudOff, null, tint = PersonaColors.Coral, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(14.dp))
            Text(title, color = PersonaColors.Ink, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text(message, color = PersonaColors.InkMuted, style = MaterialTheme.typography.bodySmall)
            if (!hint.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(hint, color = PersonaColors.Sand, style = MaterialTheme.typography.bodySmall)
            }
            if (onRetry != null) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(14.dp)) {
                    Text("Coba lagi", color = PersonaColors.Accent)
                }
            }
        }
    }
}

@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val background by animateColorAsState(
        if (selected) PersonaColors.Accent.copy(alpha = 0.16f) else PersonaColors.Surface,
        animationSpec = tween(180),
        label = "chipBackground"
    )
    val textColor by animateColorAsState(
        if (selected) PersonaColors.Accent else PersonaColors.InkMuted,
        animationSpec = tween(180),
        label = "chipText"
    )
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .border(
                1.dp,
                if (selected) PersonaColors.Accent.copy(alpha = 0.5f) else PersonaColors.Outline,
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Thin progress line used under the mini-player for buffering. */
@Composable
fun ThinProgress(progress: Float, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(250), label = "thinProgress")
    Box(modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.06f))) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(2.dp)
                .background(Brush.horizontalGradient(listOf(PersonaColors.Accent, PersonaColors.Sand)))
        )
    }
}

@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    artwork: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    isActive: Boolean = false
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) PersonaColors.Accent.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) { leading() }
        } else {
            Artwork(artwork, Modifier.size(48.dp), cornerRadius = 10)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (isActive) PersonaColors.Accent else PersonaColors.Ink,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = PersonaColors.InkMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun HorizontalCardRow(content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) { content() }
}
