package com.yourcompany.musicsocial.core.ui.preview

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource

/** False in builds without 30-second previews: play buttons are hidden and songs open in Apple Music. */
val LocalPreviewsEnabled = staticCompositionLocalOf { true }

/** [on] when this build plays previews, otherwise [off]. */
@Composable
fun previewString(@StringRes on: Int, @StringRes off: Int): String =
    stringResource(if (LocalPreviewsEnabled.current) on else off)
