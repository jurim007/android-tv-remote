package com.jurim007.androidtvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jurim007.androidtvremote.ui.theme.RemoteAccent
import com.jurim007.androidtvremote.ui.theme.RemoteMuted
import com.jurim007.androidtvremote.ui.theme.RemoteText

/** How a message is presented: its title, the explanation below it, and its look. */
internal data class Notice(val title: String, val detail: String?, val kind: NoticeKind)

internal enum class NoticeKind { NETWORK, ERROR, INFO }

private val ErrorTint = Color(0xFFFF8A8A)
private val NoticeShape = RoundedCornerShape(22.dp)

/**
 * Splits a message into a title and detail. Messages written as "Title\nDetail" keep that split;
 * a single sentence becomes the title alone.
 */
internal fun noticeOf(message: String): Notice {
    val title = message.substringBefore('\n').trim()
    val detail = message.substringAfter('\n', "").trim().ifEmpty { null }
    val lower = message.lowercase()
    val kind = when {
        listOf("wi-fi", "network", "can’t reach", "didn’t answer").any { it in lower } -> NoticeKind.NETWORK
        listOf("can’t", "could not", "couldn’t", "not supported", "unavailable", "failed", "cannot")
            .any { it in lower } -> NoticeKind.ERROR
        else -> NoticeKind.INFO
    }
    return Notice(title, detail, kind)
}

/** How long a message stays: long enough to read, longer for ones that explain what to do. */
internal fun noticeDuration(message: String): SnackbarDuration =
    if ('\n' in message || message.length > 60) SnackbarDuration.Long else SnackbarDuration.Short

/** Shows the app's messages as glass cards that match the remote, instead of plain snackbars. */
@Composable
internal fun RemoteNoticeHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        RemoteNoticeCard(noticeOf(data.visuals.message), onDismiss = data::dismiss)
    }
}

@Composable
internal fun RemoteNoticeCard(notice: Notice, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val (icon: ImageVector, tint: Color) = when (notice.kind) {
        NoticeKind.NETWORK -> Icons.Outlined.WifiOff to ErrorTint
        NoticeKind.ERROR -> Icons.Outlined.ErrorOutline to ErrorTint
        NoticeKind.INFO -> Icons.Outlined.Info to RemoteAccent
    }
    Row(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .fillMaxWidth()
            .shadow(18.dp, NoticeShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(NoticeShape)
            .background(Brush.linearGradient(listOf(Color(0xFF1E2034), Color(0xFF14152A), Color(0xFF101120))))
            .border(1.dp, tint.copy(alpha = 0.38f), NoticeShape)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = if (notice.detail == null) Alignment.CenterVertically else Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(tint.copy(alpha = 0.13f), CircleShape)
                .border(1.dp, tint.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(top = if (notice.detail == null) 0.dp else 1.dp)) {
            Text(
                text = notice.title,
                color = RemoteText,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.SemiBold,
            )
            if (notice.detail != null) {
                Spacer(Modifier.size(3.dp))
                Text(
                    text = notice.detail,
                    color = RemoteMuted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = "Dismiss", onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", tint = RemoteMuted, modifier = Modifier.size(18.dp))
        }
    }
}
