package com.rubills.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rubills.app.domain.HealthLevel

private val Light = lightColorScheme(
    primary = Color(0xFF0F6B4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB5F0D3),
    onPrimaryContainer = Color(0xFF002116),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCEE9DA),
    tertiary = Color(0xFF3E6374),
    tertiaryContainer = Color(0xFFC2E8FC),
    background = Color(0xFFF7FBF6),
    surface = Color(0xFFF7FBF6),
    error = Color(0xFFBA1A1A),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF99D4B8),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513D),
    onPrimaryContainer = Color(0xFFB5F0D3),
    secondary = Color(0xFFB3CCBF),
    secondaryContainer = Color(0xFF354B41),
    tertiary = Color(0xFFA6CCDF),
    tertiaryContainer = Color(0xFF254B5B),
    background = Color(0xFF101412),
    surface = Color(0xFF101412),
)

object Palette {
    val income = Color(0xFF1B8A5A)
    val expense = Color(0xFFC62828)
    val ok = Color(0xFF1B8A5A)
    val warn = Color(0xFFE0A100)
    val crit = Color(0xFFC62828)
    val categoryColors = listOf(
        0xFFE57373, 0xFF81C784, 0xFF64B5F6, 0xFFFFB74D, 0xFFBA68C8, 0xFF4DB6AC,
        0xFFF06292, 0xFF4FC3F7, 0xFF9575CD, 0xFFAED581, 0xFF90A4AE, 0xFFA1887F,
    )

    fun health(level: HealthLevel): Color = when (level) {
        HealthLevel.OK -> ok
        HealthLevel.WARN -> warn
        HealthLevel.CRIT -> crit
    }
}

@Composable
fun RubillsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
