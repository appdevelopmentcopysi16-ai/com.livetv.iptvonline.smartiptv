package com.livetv.iptvonline.smartiptv.IPTV.utils

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

/**
 * Edge-to-edge with dark system-bar icons for the light theme. The bar style must not follow the
 * phone's light/dark setting. Pass [dark] = true for screens that stay black.
 */
fun ComponentActivity.enableAppEdgeToEdge(dark: Boolean = false) {
    val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
    else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
}
