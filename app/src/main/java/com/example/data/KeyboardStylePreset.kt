package com.example.data

/**
 * Familiar keyboard layout & sizing presets inspired by popular mobile keyboards.
 * Applying a preset updates pad width, button dimensions, spacing, roundness, toolbar height,
 * icon scale, prediction bar height, bottom row scale, and number-row default together.
 */
enum class KeyboardStylePreset(
    val label: String,
    val subtitle: String,
    val keyHeightDp: Int,
    val keyFontSizeSp: Int,
    val keyGapDp: Int,
    val keyRowGapDp: Int,
    val keyCornerRadiusDp: Int,
    val keyboardWidthPercent: Int,
    val toolbarHeightDp: Int,
    val toolbarIconSizeDp: Int,
    val predictionBarHeightDp: Int,
    val bottomRowScalePercent: Int,
    val showNumberRow: Boolean,
    val keyFontBold: Boolean,
    val spacebarLabel: String,
) {
    KEYSCRIBE(
        label = "KeyScribe",
        subtitle = "Balanced default",
        keyHeightDp = 48,
        keyFontSizeSp = 18,
        keyGapDp = 4,
        keyRowGapDp = 5,
        keyCornerRadiusDp = 10,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 48,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 36,
        bottomRowScalePercent = 100,
        showNumberRow = true,
        keyFontBold = false,
        spacebarLabel = "KeyScribe · Slide for cursor",
    ),
    SAMSUNG(
        label = "Samsung",
        subtitle = "One UI tall keys + # row",
        keyHeightDp = 50,
        keyFontSizeSp = 19,
        keyGapDp = 5,
        keyRowGapDp = 6,
        keyCornerRadiusDp = 8,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 42,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 34,
        bottomRowScalePercent = 104,
        showNumberRow = true,
        keyFontBold = false,
        spacebarLabel = "English · Slide",
    ),
    GOOGLE(
        label = "Google",
        subtitle = "Gboard clean & airy",
        keyHeightDp = 46,
        keyFontSizeSp = 18,
        keyGapDp = 5,
        keyRowGapDp = 7,
        keyCornerRadiusDp = 7,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 44,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 34,
        bottomRowScalePercent = 102,
        showNumberRow = false,
        keyFontBold = false,
        spacebarLabel = "KeyScribe",
    ),
    IOS(
        label = "iOS",
        subtitle = "Classic slim rows",
        keyHeightDp = 44,
        keyFontSizeSp = 20,
        keyGapDp = 4,
        keyRowGapDp = 9,
        keyCornerRadiusDp = 6,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 38,
        toolbarIconSizeDp = 16,
        predictionBarHeightDp = 32,
        bottomRowScalePercent = 106,
        showNumberRow = false,
        keyFontBold = false,
        spacebarLabel = "space",
    ),
    FLEKSY(
        label = "Fleksy",
        subtitle = "Chunky tight speed keys",
        keyHeightDp = 54,
        keyFontSizeSp = 20,
        keyGapDp = 2,
        keyRowGapDp = 3,
        keyCornerRadiusDp = 12,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 40,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 32,
        bottomRowScalePercent = 108,
        showNumberRow = false,
        keyFontBold = true,
        spacebarLabel = "",
    ),
    LARGE_THUMB(
        label = "Large Thumb",
        subtitle = "Wide keyboard + taller touch targets",
        keyHeightDp = 68,
        keyFontSizeSp = 22,
        keyGapDp = 5,
        keyRowGapDp = 6,
        keyCornerRadiusDp = 12,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 42,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 36,
        bottomRowScalePercent = 110,
        showNumberRow = false,
        keyFontBold = true,
        spacebarLabel = "KeyScribe",
    ),
    T9(
        label = "T9 Nine",
        subtitle = "Classic 3×4 multi-tap pad",
        keyHeightDp = 56,
        keyFontSizeSp = 22,
        keyGapDp = 6,
        keyRowGapDp = 6,
        keyCornerRadiusDp = 12,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 42,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 36,
        bottomRowScalePercent = 100,
        showNumberRow = false,
        keyFontBold = true,
        spacebarLabel = "0 · space",
    ),
    CUSTOM(
        label = "Custom",
        subtitle = "Your tuned dimensions",
        keyHeightDp = 48,
        keyFontSizeSp = 18,
        keyGapDp = 4,
        keyRowGapDp = 5,
        keyCornerRadiusDp = 10,
        keyboardWidthPercent = 100,
        toolbarHeightDp = 48,
        toolbarIconSizeDp = 18,
        predictionBarHeightDp = 36,
        bottomRowScalePercent = 100,
        showNumberRow = true,
        keyFontBold = false,
        spacebarLabel = "KeyScribe · Slide for cursor",
    );

    companion object {
        val SELECTABLE_PRESETS: List<KeyboardStylePreset> = listOf(
            KEYSCRIBE,
            SAMSUNG,
            GOOGLE,
            IOS,
            FLEKSY,
            LARGE_THUMB,
            T9,
        )

        /**
         * Returns the exact matching preset for the given numeric dimensions, or [CUSTOM].
         */
        fun infer(
            keyHeightDp: Int,
            keyFontSizeSp: Int,
            keyGapDp: Int,
            keyRowGapDp: Int,
            keyCornerRadiusDp: Int,
            keyboardWidthPercent: Int,
            toolbarHeightDp: Int,
            toolbarIconSizeDp: Int,
            predictionBarHeightDp: Int,
            bottomRowScalePercent: Int,
        ): KeyboardStylePreset = SELECTABLE_PRESETS.firstOrNull { p ->
            p.keyHeightDp == keyHeightDp &&
                p.keyFontSizeSp == keyFontSizeSp &&
                p.keyGapDp == keyGapDp &&
                p.keyRowGapDp == keyRowGapDp &&
                p.keyCornerRadiusDp == keyCornerRadiusDp &&
                p.keyboardWidthPercent == keyboardWidthPercent &&
                p.toolbarHeightDp == toolbarHeightDp &&
                p.toolbarIconSizeDp == toolbarIconSizeDp &&
                p.predictionBarHeightDp == predictionBarHeightDp &&
                p.bottomRowScalePercent == bottomRowScalePercent
        } ?: CUSTOM
    }
}
