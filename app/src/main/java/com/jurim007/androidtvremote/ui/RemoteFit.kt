package com.jurim007.androidtvremote.ui

/**
 * Sizes for every part of the remote so it fits the screen exactly, without scrolling.
 * All values are in dp.
 */
internal data class RemoteMetrics(
    val topGap: Float,
    val headerHeight: Float,
    val shortcutsGap: Float,
    val shortcutTileHeight: Float,
    val selectorGap: Float,
    val selectorHeight: Float,
    val padGap: Float,
    val padHeight: Float,
    val buttonRowGap: Float,
    val bottomButtonSize: Float,
    val utilityGap: Float,
    val utilityHeight: Float,
    val bottomGap: Float,
)

/** The vertical gap between shortcut rows, and the padding around the grid. */
internal const val ShortcutRowGap = 8f
internal const val ShortcutGridPadding = 7f

private enum class Stage { GAP, PAD, CONTROL }

private class Part(val natural: Float, val min: Float, val stage: Stage, val count: Int = 1) {
    var value = natural
}

/**
 * Fits the remote into [height] × [width] dp.
 *
 * Every part starts at its natural size. Spare space grows the D-pad/touchpad first (up to a
 * limit), then the gaps. When space is short, the parts give way in order: the gaps first, then
 * the D-pad/touchpad height (never its width), then the buttons and bars, each only down to a
 * comfortable minimum. [reservedBottom] is space kept free at the bottom, such as for the support
 * banner; animating it resizes everything smoothly. The top and bottom gaps start equal so the
 * remote sits centered; [minTopGap] keeps the header clear of a camera cutout.
 */
internal fun fitRemote(
    height: Float,
    width: Float,
    shortcutRows: Int,
    showSelector: Boolean,
    reservedBottom: Float = 0f,
    minTopGap: Float = 10f,
): RemoteMetrics {
    val sideWidth = (width * 0.18f).coerceIn(56f, 72f)
    val padNatural = width * 0.73f
    val padMax = width * 0.92f
    val hasShortcuts = shortcutRows > 0

    val edgeGap = 28f
    val topGap = Part(maxOf(edgeGap, minTopGap), minTopGap, Stage.GAP)
    val header = Part(66f, 54f, Stage.CONTROL)
    val shortcutsGap = Part(if (hasShortcuts) 34f else 0f, if (hasShortcuts) 8f else 0f, Stage.GAP)
    val tile = Part(if (hasShortcuts) 56f else 0f, if (hasShortcuts) 44f else 0f, Stage.CONTROL, shortcutRows)
    val selectorGap = Part(if (showSelector) 22f else 0f, if (showSelector) 8f else 0f, Stage.GAP)
    val selector = Part(if (showSelector) 48f else 0f, if (showSelector) 40f else 0f, Stage.CONTROL)
    val padGap = Part(if (showSelector) 16f else 34f, 8f, Stage.GAP)
    val pad = Part(padNatural, minOf(150f, padNatural), Stage.PAD)
    val buttonRowGap = Part(14f, 8f, Stage.GAP)
    val button = Part((sideWidth + 4f).coerceAtMost(76f), 54f, Stage.CONTROL)
    val utilityGap = Part(24f, 8f, Stage.GAP)
    val utility = Part(72f, 54f, Stage.CONTROL)
    val bottomGap = Part(edgeGap, 8f, Stage.GAP)

    val parts = listOf(
        topGap, header, shortcutsGap, tile, selectorGap, selector, padGap, pad,
        buttonRowGap, button, utilityGap, utility, bottomGap,
    )
    val fixed = if (hasShortcuts) (shortcutRows - 1) * ShortcutRowGap + 2 * ShortcutGridPadding else 0f
    val available = height - reservedBottom - fixed
    val natural = parts.sumOf { (it.natural * it.count).toDouble() }.toFloat()

    if (natural <= available) {
        var extra = available - natural
        val padGrowth = minOf(extra * 0.6f, (padMax - padNatural).coerceAtLeast(0f))
        pad.value += padGrowth
        extra -= padGrowth
        val gaps = parts.filter { it.stage == Stage.GAP }
        val gapTotal = gaps.sumOf { it.natural.toDouble() }.toFloat()
        if (gapTotal > 0f) gaps.forEach { it.value += extra * it.natural / gapTotal }
    } else {
        var deficit = natural - available
        for (stage in Stage.entries) {
            if (deficit <= 0f) break
            val group = parts.filter { it.stage == stage }
            val capacity = group.sumOf { ((it.natural - it.min) * it.count).toDouble() }.toFloat()
            if (capacity <= 0f) continue
            val fraction = (deficit / capacity).coerceAtMost(1f)
            group.forEach { it.value = it.natural - (it.natural - it.min) * fraction }
            deficit -= capacity * fraction
        }
    }

    return RemoteMetrics(
        topGap = topGap.value,
        headerHeight = header.value,
        shortcutsGap = shortcutsGap.value,
        shortcutTileHeight = tile.value,
        selectorGap = selectorGap.value,
        selectorHeight = selector.value,
        padGap = padGap.value,
        padHeight = pad.value,
        buttonRowGap = buttonRowGap.value,
        bottomButtonSize = button.value,
        utilityGap = utilityGap.value,
        utilityHeight = utility.value,
        bottomGap = bottomGap.value,
    )
}

/** The total height the metrics take, for checking that they fit. */
internal fun RemoteMetrics.totalHeight(shortcutRows: Int): Float {
    val grid = if (shortcutRows > 0) {
        shortcutRows * shortcutTileHeight + (shortcutRows - 1) * ShortcutRowGap + 2 * ShortcutGridPadding
    } else {
        0f
    }
    return topGap + headerHeight + shortcutsGap + grid + selectorGap + selectorHeight + padGap +
        padHeight + buttonRowGap + bottomButtonSize + utilityGap + utilityHeight + bottomGap
}
