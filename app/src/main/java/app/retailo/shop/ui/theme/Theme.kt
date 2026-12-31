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
    MaterialTheme(colorScheme = scheme, content = content)
}
