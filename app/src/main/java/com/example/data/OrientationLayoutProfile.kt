package com.example.data

/**
 * Orientation-specific keyboard layout dimensions and strip order.
 * Stored separately for Portrait and Landscape in DataStore so adjusting or resizing
 * in one orientation never overwrites the user's preferences in the other.
 */
data class OrientationLayoutProfile(
    val keyHeightDp: Int,
    val keyboardWidthPercent: Int,
    val toolbarHeightDp: Int,
    val toolbarIconSizeDp: Int,
    val predictionBarHeightDp: Int,
    val keyGapDp: Int,
    val keyRowGapDp: Int,
    val keyCornerRadiusDp: Int,
    val keyFontSizeSp: Int,
    val keyIconSizeDp: Int,
    val bottomRowScalePercent: Int,
    val horizontalOffsetDp: Int,
    val verticalOffsetDp: Int,
    val showNumberRow: Boolean,
    val stripOrder: List<KeyboardStrip>,
) {
    fun clamped(isLandscape: Boolean): OrientationLayoutProfile = copy(
        keyHeightDp = if (isLandscape) keyHeightDp.coerceIn(24, 58) else keyHeightDp.coerceIn(32, 80),
        keyboardWidthPercent = keyboardWidthPercent.coerceIn(65, 100),
        toolbarHeightDp = toolbarHeightDp.coerceIn(26, 76),
        toolbarIconSizeDp = toolbarIconSizeDp.coerceIn(12, 32),
        predictionBarHeightDp = predictionBarHeightDp.coerceIn(24, 64),
        keyGapDp = keyGapDp.coerceIn(1, 12),
        keyRowGapDp = keyRowGapDp.coerceIn(1, 12),
        keyCornerRadiusDp = keyCornerRadiusDp.coerceIn(4, 16),
        keyFontSizeSp = keyFontSizeSp.coerceIn(12, 26),
        keyIconSizeDp = keyIconSizeDp.coerceIn(13, 28),
        bottomRowScalePercent = bottomRowScalePercent.coerceIn(85, 125),
        horizontalOffsetDp = horizontalOffsetDp.coerceIn(-48, 48),
        verticalOffsetDp = verticalOffsetDp.coerceIn(0, 40),
        stripOrder = KeyboardStripOrder.decode(KeyboardStripOrder.encode(stripOrder)),
    )

    companion object {
        val DEFAULT_PORTRAIT = OrientationLayoutProfile(
            keyHeightDp = 48,
            keyboardWidthPercent = 100,
            toolbarHeightDp = 48,
            toolbarIconSizeDp = 18,
            predictionBarHeightDp = 36,
            keyGapDp = 4,
            keyRowGapDp = 5,
            keyCornerRadiusDp = 10,
            keyFontSizeSp = 18,
            keyIconSizeDp = 20,
            bottomRowScalePercent = 100,
            horizontalOffsetDp = 0,
            verticalOffsetDp = 0,
            showNumberRow = true,
            stripOrder = KeyboardStripOrder.DEFAULT,
        )

        /** Compact Gboard-matched defaults for Landscape so over half the screen stays visible. */
        val DEFAULT_LANDSCAPE = OrientationLayoutProfile(
            keyHeightDp = 30,
            keyboardWidthPercent = 100,
            toolbarHeightDp = 34,
            toolbarIconSizeDp = 16,
            predictionBarHeightDp = 28,
            keyGapDp = 3,
            keyRowGapDp = 3,
            keyCornerRadiusDp = 8,
            keyFontSizeSp = 15,
            keyIconSizeDp = 16,
            bottomRowScalePercent = 104,
            horizontalOffsetDp = 0,
            verticalOffsetDp = 0,
            showNumberRow = false,
            stripOrder = KeyboardStripOrder.DEFAULT,
        )
    }
}

fun KeyboardSettings.portraitProfile(): OrientationLayoutProfile = OrientationLayoutProfile(
    keyHeightDp = keyHeightDp,
    keyboardWidthPercent = keyboardWidthPercent,
    toolbarHeightDp = toolbarHeightDp,
    toolbarIconSizeDp = toolbarIconSizeDp,
    predictionBarHeightDp = predictionBarHeightDp,
    keyGapDp = keyGapDp,
    keyRowGapDp = keyRowGapDp,
    keyCornerRadiusDp = keyCornerRadiusDp,
    keyFontSizeSp = keyFontSizeSp,
    keyIconSizeDp = keyIconSizeDp,
    bottomRowScalePercent = bottomRowScalePercent,
    horizontalOffsetDp = keyboardHorizontalOffsetDp,
    verticalOffsetDp = keyboardVerticalOffsetDp,
    showNumberRow = showNumberRow,
    stripOrder = stripOrder,
).clamped(isLandscape = false)

fun KeyboardSettings.landscapeProfile(): OrientationLayoutProfile = OrientationLayoutProfile(
    keyHeightDp = landscapeKeyHeightDp,
    keyboardWidthPercent = landscapeKeyboardWidthPercent,
    toolbarHeightDp = landscapeToolbarHeightDp,
    toolbarIconSizeDp = landscapeToolbarIconSizeDp,
    predictionBarHeightDp = landscapePredictionBarHeightDp,
    keyGapDp = landscapeKeyGapDp,
    keyRowGapDp = landscapeKeyRowGapDp,
    keyCornerRadiusDp = landscapeKeyCornerRadiusDp,
    keyFontSizeSp = landscapeKeyFontSizeSp,
    keyIconSizeDp = landscapeKeyIconSizeDp,
    bottomRowScalePercent = landscapeBottomRowScalePercent,
    horizontalOffsetDp = landscapeHorizontalOffsetDp,
    verticalOffsetDp = landscapeVerticalOffsetDp,
    showNumberRow = landscapeShowNumberRow,
    stripOrder = landscapeStripOrder,
).clamped(isLandscape = true)

fun KeyboardSettings.activeLayoutFor(isLandscape: Boolean): OrientationLayoutProfile =
    if (isLandscape) landscapeProfile() else portraitProfile()

/**
 * Returns a copy of [KeyboardSettings] whose active-orientation fields are populated
 * from [profile], allowing live previews and panels to read a single unified view.
 */
fun KeyboardSettings.withActiveProfile(profile: OrientationLayoutProfile, isLandscape: Boolean): KeyboardSettings =
    if (isLandscape) {
        copy(
            landscapeKeyHeightDp = profile.keyHeightDp,
            landscapeKeyboardWidthPercent = profile.keyboardWidthPercent,
            landscapeToolbarHeightDp = profile.toolbarHeightDp,
            landscapeToolbarIconSizeDp = profile.toolbarIconSizeDp,
            landscapePredictionBarHeightDp = profile.predictionBarHeightDp,
            landscapeKeyGapDp = profile.keyGapDp,
            landscapeKeyRowGapDp = profile.keyRowGapDp,
            landscapeKeyCornerRadiusDp = profile.keyCornerRadiusDp,
            landscapeKeyFontSizeSp = profile.keyFontSizeSp,
            landscapeKeyIconSizeDp = profile.keyIconSizeDp,
            landscapeBottomRowScalePercent = profile.bottomRowScalePercent,
            landscapeHorizontalOffsetDp = profile.horizontalOffsetDp,
            landscapeVerticalOffsetDp = profile.verticalOffsetDp,
            landscapeShowNumberRow = profile.showNumberRow,
            landscapeStripOrder = profile.stripOrder,
            keyHeightDp = profile.keyHeightDp,
            keyboardWidthPercent = profile.keyboardWidthPercent,
            toolbarHeightDp = profile.toolbarHeightDp,
            toolbarIconSizeDp = profile.toolbarIconSizeDp,
            predictionBarHeightDp = profile.predictionBarHeightDp,
            keyGapDp = profile.keyGapDp,
            keyRowGapDp = profile.keyRowGapDp,
            keyCornerRadiusDp = profile.keyCornerRadiusDp,
            keyFontSizeSp = profile.keyFontSizeSp,
            keyIconSizeDp = profile.keyIconSizeDp,
            bottomRowScalePercent = profile.bottomRowScalePercent,
            keyboardHorizontalOffsetDp = profile.horizontalOffsetDp,
            keyboardVerticalOffsetDp = profile.verticalOffsetDp,
            showNumberRow = profile.showNumberRow,
            stripOrder = profile.stripOrder,
        )
    } else {
        copy(
            keyHeightDp = profile.keyHeightDp,
            keyboardWidthPercent = profile.keyboardWidthPercent,
            toolbarHeightDp = profile.toolbarHeightDp,
            toolbarIconSizeDp = profile.toolbarIconSizeDp,
            predictionBarHeightDp = profile.predictionBarHeightDp,
            keyGapDp = profile.keyGapDp,
            keyRowGapDp = profile.keyRowGapDp,
            keyCornerRadiusDp = profile.keyCornerRadiusDp,
            keyFontSizeSp = profile.keyFontSizeSp,
            keyIconSizeDp = profile.keyIconSizeDp,
            bottomRowScalePercent = profile.bottomRowScalePercent,
            keyboardHorizontalOffsetDp = profile.horizontalOffsetDp,
            keyboardVerticalOffsetDp = profile.verticalOffsetDp,
            showNumberRow = profile.showNumberRow,
            stripOrder = profile.stripOrder,
        )
    }
