package com.collection.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fond de page parchemin, légèrement assombri sur les bords. */
@Composable
fun PaperBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val l = lib
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(l.paper)
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color.Transparent, l.paperEdge.copy(alpha = 0.85f)),
                        center = center,
                        radius = size.maxDimension * 0.75f,
                    ),
                )
            },
        content = content,
    )
}

/** Fleuron : deux filets dorés et un losange central. */
@Composable
fun Ornament(modifier: Modifier = Modifier, color: Color = lib.gold, width: Dp = 160.dp) {
    Canvas(modifier.width(width).height(12.dp)) {
        val cy = size.height / 2
        val cx = size.width / 2
        val d = 5.dp.toPx()
        val gap = 12.dp.toPx()
        drawLine(color, Offset(0f, cy), Offset(cx - gap, cy), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        drawLine(color, Offset(cx + gap, cy), Offset(size.width, cy), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color, 1.6.dp.toPx(), Offset(cx - gap + 3.dp.toPx(), cy))
        drawCircle(color, 1.6.dp.toPx(), Offset(cx + gap - 3.dp.toPx(), cy))
        val p = Path().apply {
            moveTo(cx, cy - d); lineTo(cx + d, cy); lineTo(cx, cy + d); lineTo(cx - d, cy); close()
        }
        drawPath(p, color)
    }
}

/** Titre de rubrique centré, souligné d'un fleuron. */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = MaterialTheme.typography.titleLarge, color = lib.ink, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = lib.inkSoft,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(6.dp))
        Ornament()
    }
}

/** Feuillet clair à filet doré, posé sur la page. */
@Composable
fun LibraryCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val l = lib
    val m = modifier
        .fillMaxWidth()
        .shadow(3.dp, shape, ambientColor = l.leatherDark, spotColor = l.leatherDark)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = m, shape = shape, color = l.card, border = BorderStroke(1.dp, l.rule)) {
            Column(content = content)
        }
    } else {
        Surface(modifier = m, shape = shape, color = l.card, border = BorderStroke(1.dp, l.rule)) {
            Column(content = content)
        }
    }
}

/** Panneau de cuir avec double filet doré, façon plat de reliure. */
@Composable
fun LeatherPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val l = lib
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.linearGradient(listOf(l.leather, l.leatherDark)))
            .drawBehind {
                val i1 = 7.dp.toPx()
                val i2 = 11.dp.toPx()
                drawRoundRect(
                    l.gold.copy(alpha = 0.9f), Offset(i1, i1), Size(size.width - 2 * i1, size.height - 2 * i1),
                    CornerRadius(6.dp.toPx()), style = Stroke(1.2.dp.toPx()),
                )
                drawRoundRect(
                    l.gold.copy(alpha = 0.5f), Offset(i2, i2), Size(size.width - 2 * i2, size.height - 2 * i2),
                    CornerRadius(4.dp.toPx()), style = Stroke(0.6.dp.toPx()),
                )
            }
            .padding(26.dp),
        content = content,
    )
}

/** Anneau de progression doré. */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 110.dp,
    stroke: Dp = 7.dp,
    color: Color = lib.goldBright,
    track: Color = lib.gold.copy(alpha = 0.25f),
    center: @Composable BoxScope.() -> Unit,
) {
    val shown by animateFloatAsState(progress, tween(800, easing = FastOutSlowInEasing), label = "anneau")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val inset = s / 2
            val arcSize = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(s))
            drawArc(
                color, -90f, 360f * shown.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize,
                style = Stroke(s, cap = StrokeCap.Round),
            )
        }
        center()
    }
}

/** Barre de progression fine, remplissage doré. */
@Composable
fun GoldBar(progress: Float, modifier: Modifier = Modifier, color: Color = lib.gold, height: Dp = 6.dp) {
    val l = lib
    val shown by animateFloatAsState(progress, tween(600, easing = FastOutSlowInEasing), label = "barre")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(l.rule.copy(alpha = 0.45f)),
    ) {
        if (shown > 0.001f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(shown.coerceIn(0.015f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.75f), color))),
            )
        }
    }
}

/**
 * Pièce de 2 € dessinée : anneau doré et cœur argenté quand elle est possédée,
 * simple cercle en pointillés quand elle manque.
 */
@Composable
fun Coin(owned: Boolean, modifier: Modifier = Modifier, label: String? = null, small: Boolean = false) {
    val l = lib
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val c = center
            if (owned) {
                drawCircle(Color.Black.copy(alpha = 0.18f), r * 0.98f, c + Offset(0f, r * 0.06f))
                drawCircle(
                    Brush.radialGradient(
                        listOf(l.goldBright, l.gold, Color(0xFF7A5A1E)),
                        center = c - Offset(r * 0.3f, r * 0.3f), radius = r * 1.6f,
                    ),
                    r * 0.96f, c,
                )
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.White, l.silver, Color(0xFF8E8A82)),
                        center = c - Offset(r * 0.25f, r * 0.25f), radius = r * 1.1f,
                    ),
                    r * 0.64f, c,
                )
                drawCircle(Color(0xFF6B4F1A).copy(alpha = 0.5f), r * 0.64f, c, style = Stroke(r * 0.03f))
                drawCircle(Color(0xFF6B4F1A).copy(alpha = 0.6f), r * 0.96f, c, style = Stroke(r * 0.04f))
            } else {
                drawCircle(l.card.copy(alpha = 0.6f), r * 0.94f, c)
                drawCircle(
                    l.inkSoft.copy(alpha = 0.55f), r * 0.94f, c,
                    style = Stroke(
                        width = if (small) 1.2.dp.toPx() else 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * 0.16f, r * 0.12f)),
                    ),
                )
            }
        }
        if (label != null) {
            Text(
                label,
                fontFamily = Playfair,
                fontWeight = FontWeight.Bold,
                fontSize = if (small) 11.sp else 15.sp,
                color = if (owned) Color(0xFF2B2520) else l.inkSoft,
            )
        }
    }
}

/** Petit dos de livre : rempli et doré quand le livre est possédé. */
@Composable
fun SpineIcon(owned: Boolean, color: Color, modifier: Modifier = Modifier) {
    val l = lib
    Canvas(modifier.size(width = 22.dp, height = 34.dp)) {
        val cr = CornerRadius(3.dp.toPx())
        if (owned) {
            drawRoundRect(color, cornerRadius = cr)
            val band = 2.dp.toPx()
            listOf(0.14f, 0.22f, 0.78f, 0.86f).forEach { f ->
                drawRect(l.goldBright, Offset(0f, size.height * f), Size(size.width, band * 0.7f))
            }
            drawRect(l.goldBright.copy(alpha = 0.9f), Offset(size.width * 0.3f, size.height * 0.4f), Size(size.width * 0.4f, size.height * 0.2f))
        } else {
            drawRoundRect(
                l.inkSoft.copy(alpha = 0.55f), cornerRadius = cr,
                style = Stroke(1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))),
            )
        }
    }
}

/** Zone tactile ronde autour d'un symbole qui se coche d'un appui. */
@Composable
fun ToggleTarget(onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

data class ShelfBook(val title: String, val owned: Int, val total: Int, val color: Color)

/** Étagère : un dos de reliure par collection, avec son avancement. */
@Composable
fun Shelf(books: List<ShelfBook>, onClick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val l = lib
    Column(modifier.fillMaxWidth()) {
        // Au-delà de 4 collections, l'étagère défile plutôt que d'écraser les dos.
        val scrolls = books.size > 4
        Row(
            Modifier.fillMaxWidth()
                .then(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            books.forEachIndexed { i, b ->
                val p = if (b.total == 0) 0f else b.owned.toFloat() / b.total
                // Hauteurs légèrement différentes, comme de vrais livres.
                val h = listOf(178.dp, 164.dp, 186.dp, 170.dp)[i % 4]
                Column(
                    Modifier
                        .then(if (scrolls) Modifier.width(80.dp) else Modifier.weight(1f))
                        .height(h)
                        .shadow(4.dp, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(
                            Brush.horizontalGradient(
                                0f to b.color.copy(alpha = 0.85f),
                                0.35f to b.color,
                                1f to Color.Black.copy(alpha = 0.35f).compositeOver(b.color),
                            ),
                        )
                        .clickable { onClick(i) }
                        .drawBehind {
                            val band = 1.5.dp.toPx()
                            listOf(14.dp, 19.dp).forEach { y ->
                                drawRect(l.goldBright, Offset(0f, y.toPx()), Size(size.width, band))
                                drawRect(l.goldBright, Offset(0f, size.height - y.toPx()), Size(size.width, band))
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        b.title,
                        fontFamily = Playfair,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        color = l.goldBright,
                        textAlign = TextAlign.Center,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(percent(b.owned, b.total), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFFF6EBD0))
                        Text("${b.owned}/${b.total}", fontFamily = Lora, fontSize = 10.sp, color = Color(0xFFF6EBD0).copy(alpha = 0.8f))
                        Spacer(Modifier.height(6.dp))
                        GoldBar(p, color = l.goldBright, height = 3.dp)
                    }
                }
            }
        }
        // La planche de l'étagère.
        Box(
            Modifier
                .fillMaxWidth()
                .height(14.dp)
                .shadow(5.dp, RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(l.wood.copy(alpha = 0.85f), l.wood, Color.Black.copy(alpha = 0.5f).compositeOver(l.wood))))
                .border(0.5.dp, Color.Black.copy(alpha = 0.3f)),
        )
    }
}

private fun Color.compositeOver(background: Color): Color {
    val a = alpha + background.alpha * (1 - alpha)
    fun ch(f: Float, b: Float) = (f * alpha + b * background.alpha * (1 - alpha)) / a
    return Color(ch(red, background.red), ch(green, background.green), ch(blue, background.blue), a)
}
