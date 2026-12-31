package app.retailo.shop.ui.theme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.retailo.shop.data.*

@Composable fun RetailoTheme(appearance: Obj, content: @Composable () -> Unit) {
    val dark = when (appearance.s("mode")) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val brand = when (appearance.s("theme")) {
        "saffron" -> Color(0xffa5490a)
        "ocean" -> Color(0xff03699b)
        "emerald" -> Color(0xff047857)
        "bordeaux" -> Color(0xff993050)
        "onyx" -> Color(0xff293445)
        else -> Indigo
    }
    val scheme = if (dark) darkColorScheme(primary = androidx.compose.ui.graphics.lerp(brand, Color.White, .58f),
        background = Color(0xff111522), surface = Color(0xff1c2232), onPrimary = Color(0xff121528))
    else lightColorScheme(primary = brand, onPrimary = Color.White, background = Canvas,
        surface = Color.White, onSurface = Ink, onBackground = Ink)
    MaterialTheme(colorScheme = scheme.copy(
        primaryContainer = androidx.compose.ui.graphics.lerp(scheme.surface,scheme.primary,.12f),
        onPrimaryContainer = scheme.primary,
        onSurfaceVariant = if(dark) Color(0xffabb5c9) else Color(0xff58667b),
        outlineVariant = if(dark) Color(0xff313b50) else Color(0xffe3e7ef),
        outline = if(dark) Color(0xff8390a5) else Color(0xffa6afbf)
    ), typography = RetailoType, content = content)
}
