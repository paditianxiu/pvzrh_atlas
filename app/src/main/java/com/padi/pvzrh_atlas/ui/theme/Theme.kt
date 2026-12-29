package com.padi.pvzrh_atlas.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.materialkolor.DynamicMaterialTheme
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicMaterialThemeState

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)


@Composable
fun NewComposeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    amoled: Boolean = false,
    colorSeed: Color = Color.Green,
    paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    content: @Composable () -> Unit
) {
    var materialThemeState = rememberDynamicMaterialThemeState(
        seedColor = colorSeed,
        isDark = darkTheme,
        style = paletteStyle,
        isAmoled = amoled
    )

    var colorScheme = materialThemeState.colorScheme
    if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current

        colorScheme = when {
            darkTheme && amoled -> dynamicDarkColorScheme(context).copy(
                background = Color.Black,
                surface = Color.Black
            )

            darkTheme && !amoled -> dynamicDarkColorScheme(context)
            else -> dynamicLightColorScheme(context)
        }
    }


    materialThemeState = rememberDynamicMaterialThemeState(
        seedColor = colorSeed,
        isDark = darkTheme,
        style = paletteStyle,
        isAmoled = amoled,
        modifyColorScheme = { colorScheme }
    )

    DynamicMaterialTheme(
        state = materialThemeState,
        animate = true,
        animationSpec = tween(
            durationMillis = 200,
            easing = FastOutSlowInEasing
        ),
        typography = Typography,
        content = {
            MaterialExpressiveTheme(
                colorScheme = MaterialTheme.colorScheme,
                motionScheme = MotionScheme.expressive(),
                shapes = ExpressiveShapes,
                typography = Typography,
                content = content
            )
        }
    )
}