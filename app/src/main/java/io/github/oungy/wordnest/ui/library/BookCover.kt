package io.github.oungy.wordnest.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.ui.components.Glyph
import io.github.oungy.wordnest.ui.components.Mark
import io.github.oungy.wordnest.ui.components.tightLayout

private enum class Edition(val ink: Color, val paper: Color, val detail: Color) {
    Dawn(Color(0xFFAF381E), Color(0xFFFFB170), Color(0xFFFFE9AE)),
    Tide(Color(0xFF004F65), Color(0xFF52B8BF), Color(0xFFF9EBB9)),
    Arch(Color(0xFF2246B5), Color(0xFF93C9FF), Color(0xFFFFA251)),
    Print(Color(0xFF811D45), Color(0xFFFF8D8A), Color(0xFFFFE0B1)),
    Orbit(Color(0xFF46277D), Color(0xFFB89AF7), Color(0xFFFFBD73)),
    Fold(Color(0xFF182738), Color(0xFF9CBDFF), Color(0xFFE8E5D9)),
}

private fun edition(book: StudyBook): Edition = when (book.level) {
    "A1" -> Edition.Dawn
    "A2" -> Edition.Tide
    "B1" -> Edition.Arch
    "B2" -> Edition.Print
    "C1" -> Edition.Orbit
    "C2" -> Edition.Fold
    else -> Edition.entries[Math.floorMod(book.id.hashCode(), Edition.entries.size)]
}

// The typography below is part of the artwork. The adjacent title carries scalable,
// accessible text, so TalkBack only announces the book once.
@Composable
internal fun BookCover(book: StudyBook, width: Dp = 76.dp) {
    val art = edition(book)
    // A uniform round rect keeps the hardware clip intact for rotated covers on API 26.
    val shape = RoundedCornerShape(width * .075f)
    val density = LocalDensity.current
    val titleSize = with(density) { (width * .102f).toSp() }
    val levelSize = with(density) { (width * .29f).toSp() }
    Box(Modifier.width(width).aspectRatio(1f / 1.4f).clearAndSetSemantics { }
        .shadow(width * .055f, shape, clip = true).background(art.ink)) {
        Canvas(Modifier.matchParentSize()) {
            scale(size.width / 100f, size.height / 140f, pivot = Offset.Zero) {
                illustration(art)
                drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(.29f), Color.White.copy(.13f),
                    Color.Black.copy(.1f), Color.Transparent), 0f, 11f), size = Size(11f, 140f))
                drawLine(Color.White.copy(.26f), Offset(6.5f, 0f), Offset(6.5f, 140f), .7f)
                drawRect(Color.White.copy(.25f), Offset(4f, 137f), Size(94f, 1.2f))
            }
        }
        Column(Modifier.padding(start = width * .15f, top = width * .075f, end = width * .06f)) {
            if (book.level == null) {
                Box(Modifier.height(width * .36f)) { Mark(Glyph.Pen, width * .27f, Color.White) }
            } else {
                Text(book.level, style = TextStyle(color = Color.White, fontSize = levelSize,
                    lineHeight = levelSize * 1.16f, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif))
            }
            if (width >= 50.dp) Text(book.title, style = TextStyle(color = Color.White, fontSize = titleSize,
                lineHeight = titleSize * 1.16f, fontWeight = FontWeight.Medium),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun DrawScope.illustration(art: Edition) {
    val ink = art.ink
    val paper = art.paper
    val detail = art.detail
    val ivory = Color(0xFFFFF5DD)
    when (art) {
        Edition.Dawn -> {
            drawCircle(detail, 29f, Offset(61f, 102f))
            drawRect(ink, Offset(0f, 102f), Size(100f, 38f))
            repeat(6) { n ->
                val y = 104f + n * 6f
                drawLine(if (n < 3) detail else paper, Offset(0f, y), Offset(100f, y), 1f + n * .7f)
            }
            drawCircle(ink, 28f, Offset(7f, 124f))
            drawCircle(paper, 24f, Offset(6f, 128f))
        }
        Edition.Tide -> {
            drawCircle(detail, 10f, Offset(74f, 82f))
            repeat(8) { i ->
                val y = 84f + i * 7.5f
                val crest = Path().apply {
                    moveTo(-5f, y + 7f)
                    cubicTo(39f, y - 34f, 51f, y + 42f, 112f, y + 2f)
                }
                drawPath(crest, if (i == 0 || i == 4) ivory else paper, style = Stroke(if (i == 0) 3f else 2f))
            }
        }
        Edition.Arch -> {
            drawCircle(detail, 9.5f, Offset(82f, 78f))
            repeat(5) { i ->
                val x = 13f + 6.5f * i
                val y = 104f + i * 2f
                drawPath(Path().apply {
                    moveTo(x, 144f)
                    lineTo(x, y)
                    cubicTo(x, y - 39f, x + 53f, y - 39f, x + 53f, y)
                    lineTo(x + 53f, 144f)
                }, if (i == 0) ivory else paper, style = Stroke(2.8f))
            }
            repeat(4) { i ->
                drawRect(if (i % 2 == 0) detail else ivory, Offset(82f - i * 13f, 114f + i * 6f),
                    Size(60f, 6f))
            }
        }
        Edition.Print -> {
            drawCircle(paper, 28f, Offset(35f, 103f))
            rotate(-34f, Offset(57f, 106f)) {
                repeat(8) { i ->
                    drawRect(if (i % 2 == 0) detail else ink, Offset(17f, 91f + i * 6f), Size(106f, 5f))
                }
            }
            drawCircle(detail, 4f, Offset(87f, 72f))
        }
        Edition.Orbit -> {
            val center = Offset(56f, 105f)
            drawCircle(paper, 24f, center)
            drawCircle(ink, 21f, Offset(63f, 101f))
            rotate(-25f, center) {
                repeat(3) { i ->
                    val h = 8f + i * 5f
                    drawOval(ivory, Offset(8f, 105f - h), Size(96f, 2f * h), style = Stroke(1f))
                }
            }
            drawCircle(detail, 8f, Offset(82f, 76f))
            drawCircle(detail, 3f, Offset(27f, 124f))
            drawCircle(ivory, 2f, Offset(23f, 77f))
        }
        Edition.Fold -> {
            drawCircle(paper, 10f, Offset(78f, 78f))
            val pivot = Offset(25f, 133f)
            repeat(9) { i ->
                rotate(8.5f * i, pivot) {
                    drawPath(Path().apply {
                        moveTo(25f, 133f)
                        lineTo(20f, 75f)
                        lineTo(35f, 69f)
                        close()
                    }, if (i % 2 == 0) detail else paper)
                }
            }
        }
    }
}

@Composable
internal fun BookFan(books: List<StudyBook>) {
    val width = if (tightLayout()) 40.dp else 52.dp
    Box(Modifier.size(width * 2, width * 1.7f), contentAlignment = Alignment.Center) {
        for ((index, offset) in listOf(1 to -1, 2 to 1, 0 to 0)) {
            val book = books.getOrNull(index) ?: continue
            Box(Modifier.offset(x = width * (.38f * offset), y = if (offset == 0) (-3).dp else 2.dp)
                .rotate(offset * 17f)) {
                BookCover(book, width)
            }
        }
    }
}
