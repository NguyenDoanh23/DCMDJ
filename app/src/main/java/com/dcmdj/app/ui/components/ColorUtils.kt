package com.dcmdj.app.ui.components

import androidx.compose.ui.graphics.Color

/** Linear interpolation between two colours. t in [0,1]. */
fun lerpColor(a: Color, b: Color, t: Float): Color {
    val ct = t.coerceIn(0f, 1f)
    return Color(
        red   = a.red   + (b.red   - a.red)   * ct,
        green = a.green + (b.green - a.green) * ct,
        blue  = a.blue  + (b.blue  - a.blue)  * ct,
        alpha = a.alpha + (b.alpha - a.alpha) * ct
    )
}
