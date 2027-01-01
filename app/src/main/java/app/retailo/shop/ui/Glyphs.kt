package app.retailo.shop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*

// One 24-unit stroke grid for navigation, actions and empty states.
enum class Mark(private val data: String) {
    Previous("M15 6L9 12L15 18"),
    Calendar("M4 5H20V21H4Z M4 10H20 M8 3V7 M16 3V7 M8 14H10 M14 14H16 M8 17H10"),
    Home("M3 10L12 3L21 10V20Q21 21 20 21H15V14H9V21H4Q3 21 3 20Z"),
    Bills("M5 3H19V21L15.5 19L12 21L8.5 19L5 21Z M9 8H15 M9 12H13"),
    Menu("M4 6H20 M4 12H20 M4 18H20"),
    Box("M3 7L12 2L21 7V17L12 22L3 17Z M3 7L12 12L21 7 M12 12V22 M7.5 4.5L16.5 9.5"),
    People("M3 20V18Q3 14 9 14Q15 14 15 18V20 M9 4A3.5 3.5 0 1 1 9 11A3.5 3.5 0 1 1 9 4 M16 5Q21 8 16 11 M18 15Q21 16 21 20"),
    Book("M6 3H20V21H6Q3 21 3 18V6Q3 3 6 3Z M3 18Q3 15 6 15H20 M8 8H15 M8 11H12"),
    Cash("M20 8H6Q3 8 3 5Q3 3 6 3H18V8 M3 5V18Q3 21 6 21H20V16 M20 8V12 M21 12H16Q12 14 16 16H21Z"),
    Cart("M2 3H5L8 16H19L22 7H6 M9 19A1 1 0 1 1 9 21A1 1 0 1 1 9 19 M18 19A1 1 0 1 1 18 21A1 1 0 1 1 18 19"),
    Truck("M2 17V5H14V17H9 M14 9H18L22 13V17H21 M14 17H16 M4 17H2 M6.5 15A2.5 2.5 0 1 0 6.5 20A2.5 2.5 0 1 0 6.5 15 M18.5 15A2.5 2.5 0 1 0 18.5 20A2.5 2.5 0 1 0 18.5 15"),
    Chat("M21 11Q21 20 12 20Q9 20 7 19L3 21L4 16Q2 13 3 9Q5 3 12 3Q21 3 21 11Z M8 10H16 M8 14H13"),
    Shield("M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5Z M8.5 12L11 14.5L16 9"),
    Time("M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3 M12 7V12L16 14"),
    Device("M3 4H21V17H3Z M12 17V21 M8 21H16"),
    Settings("M3 6H8 M12 6H21 M3 12H14 M18 12H21 M3 18H6 M10 18H21 M8 4V8H12V4Z M14 10V14H18V10Z M6 16V20H10V16Z"),
    Store("M3 10L5 4H19L21 10Q21 15 15 12Q12 15 9 12Q3 15 3 10Z M5 14V21H19V14 M10 21V16H14V21"),
    Plus("M5 12H19 M12 5V19"), Minus("M5 12H19"),
    Next("M9 6L15 12L9 18"), Down("M6 9L12 15L18 9"),
    Search("M10 3A7 7 0 1 0 10 17A7 7 0 1 0 10 3 M15 15L21 21"),
    Scan("M3 8V4H7 M17 4H21V8 M21 16V20H17 M7 20H3V16 M7 9V15 M10 9V15 M14 9V15 M17 9V15"),
    Eye("M2 12Q12 -3 22 12Q12 27 2 12Z M12 9A3 3 0 1 1 12 15A3 3 0 1 1 12 9"),
    Hidden("M3 3L21 21 M3 11L2 12Q8 21 15 18 M9 6Q16 4 22 12L19 15 M10 10Q8 15 14 14"),
    Trash("M3 6H21 M9 6V3H15V6 M6 6L7 21H17L18 6 M10 10V17 M14 10V17"),
    Exit("M10 4H4V20H10 M9 12H21 M16 7L21 12L16 17"),
    Check("M4 12L10 18L21 6");

    val path by lazy { PathParser().parsePathString(data).toPath() }
}

@Composable fun Glyph(mark: Mark, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, description: String? = null) {
    Canvas(modifier.size(22.dp).semantics { if (description != null) contentDescription = description }) {
        scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(mark.path,tint,style = Stroke(width = 1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable fun Tile(mark: Mark, modifier: Modifier = Modifier, tone: Color = colors.primary) {
    Box(modifier.size(40.dp).background(tone.copy(alpha = .11f),RoundedCornerShape(12.dp)),contentAlignment = Alignment.Center) {
        Glyph(mark,tint = tone)
    }
}

@Composable fun Empty(mark: Mark, title: String, detail: String = "") {
    Column(Modifier.fillMaxWidth().padding(20.dp,32.dp),horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(mark,Modifier.size(52.dp))
        Heading(title)
        if (detail.isNotBlank()) Hint(detail)
    }
}
