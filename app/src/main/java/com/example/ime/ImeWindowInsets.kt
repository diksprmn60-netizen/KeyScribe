package com.example.ime

internal fun resolveImeBottomInsetPx(
    navigationBarBottomPx: Int,
    tappableElementBottomPx: Int,
): Int = maxOf(0, navigationBarBottomPx, tappableElementBottomPx)
