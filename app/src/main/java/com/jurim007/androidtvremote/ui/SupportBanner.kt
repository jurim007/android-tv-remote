package com.jurim007.androidtvremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jurim007.androidtvremote.ui.theme.RemoteAccent
import com.jurim007.androidtvremote.ui.theme.RemoteBorder
import com.jurim007.androidtvremote.ui.theme.RemoteMuted
import com.jurim007.androidtvremote.ui.theme.RemoteText

/** The banner's height, and the gap kept between it and the controls above. */
internal const val SupportBannerHeight = 60f
internal const val SupportBannerGap = 14f

private val BannerShape = RoundedCornerShape(percent = 50)
private val HeartTileBackground = Color(0xFF2E2B4D)

/** A slim, dismissible support banner shown at the bottom of the remote. */
@Composable
internal fun SupportBanner(onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SupportBannerHeight.dp)
            .bannerGlow()
            .clip(BannerShape)
            .background(
                Brush.linearGradient(listOf(Color(0xFF1B1B2B), Color(0xFF13131E), Color(0xFF161626))),
            )
            .border(1.dp, Color(0xFF67638B), BannerShape)
            .clickable(onClickLabel = "Support TVControl", onClick = onOpen)
            .padding(start = 11.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SupportHeart(Modifier.size(38.dp), iconSize = 22.dp)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(1.dp).height(30.dp).background(RemoteBorder.copy(alpha = 0.7f)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Support TVControl",
                color = RemoteText,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                letterSpacing = 0.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Like the app? Consider supporting its development.",
                color = RemoteMuted,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFF282A39))
                .clickable(onClickLabel = "Hide support banner", onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Hide support banner",
                tint = RemoteText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * A soft lavender halo hugging the pill on every side. Drawn by hand because Android's shadows
 * are lit from above and would fall below the banner instead.
 */
private fun Modifier.bannerGlow(): Modifier = drawBehind {
    val step = 1.dp.toPx()
    for (layer in 8 downTo 1) {
        val spread = layer * step
        drawRoundRect(
            color = RemoteAccent.copy(alpha = 0.02f),
            topLeft = Offset(-spread, -spread),
            size = Size(size.width + 2 * spread, size.height + 2 * spread),
            cornerRadius = CornerRadius(size.height / 2 + spread),
        )
    }
}

/** The heart on a soft accent tile, used by the banner and the support sheet. */
@Composable
internal fun SupportHeart(modifier: Modifier = Modifier, iconSize: Dp = 22.dp, corner: Dp = 12.dp) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .background(HeartTileBackground, shape)
            .border(1.dp, RemoteAccent.copy(alpha = 0.18f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.FavoriteBorder,
            contentDescription = null,
            tint = RemoteAccent,
            modifier = Modifier.size(iconSize),
        )
    }
}
