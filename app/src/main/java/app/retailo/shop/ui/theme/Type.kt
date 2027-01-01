package app.retailo.shop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private fun face(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp)

val RetailoType = Typography(
    titleLarge = face(23,29,FontWeight.Bold,-.65),
    titleMedium = face(17,23,FontWeight.SemiBold,-.3),
    titleSmall = face(15,21,FontWeight.SemiBold,-.15),
    bodyLarge = face(15,22,FontWeight.Normal,-.1),
    bodyMedium = face(13,19,FontWeight.Normal),
    labelLarge = face(15,20,FontWeight.SemiBold,-.1),
    labelMedium = face(12,16,FontWeight.Medium)
)
