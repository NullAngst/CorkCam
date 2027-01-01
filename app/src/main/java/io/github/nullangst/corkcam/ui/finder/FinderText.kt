package io.github.nullangst.corkcam.ui.finder

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import io.github.nullangst.corkcam.ui.FinderColors
import io.github.nullangst.corkcam.ui.FinderFont

/** The camera screen's text sizes. */
object FinderText {
    private fun style(size: Int, line: Int, weight: FontWeight) =
        TextStyle(fontFamily = FinderFont, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

    /** On the wheel. */
    val Dial = style(23, 26, FontWeight.SemiBold)
    val Picked = style(20, 24, FontWeight.SemiBold)
    /** Names of films and lenses. */
    val Name = style(18, 20, FontWeight.SemiBold)
    val Detail = style(17, 20, FontWeight.Medium)
    val Scale = style(18, 20, FontWeight.Medium)
    val Button = style(16, 19, FontWeight.Medium)
    val Note = style(17, 21, FontWeight.SemiBold)
    val Countdown = style(96, 100, FontWeight.SemiBold)
}

/** A name over a detail, the way a cartridge and a lens barrel are labeled. */
@Composable
fun TwoLines(title: String, detail: String, color: Color, align: Alignment.Horizontal = Alignment.Start, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = align) {
        Text(title, style = FinderText.Name, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = FinderText.Detail, color = FinderColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
