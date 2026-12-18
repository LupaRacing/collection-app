package com.collection.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.collection.app.R

/** Palette « bibliothèque ancienne » de nuit : bois sombre, cuir, dorures. */
@Immutable
data class LibraryColors(
    val paper: Color,        // fond de page
    val paperEdge: Color,    // bords de page, plus sombres (vignettage)
    val card: Color,         // feuillet posé sur la page
    val ink: Color,          // encre principale
    val inkSoft: Color,      // encre pâlie
    val leather: Color,      // cuir bordeaux
    val leatherDark: Color,
    val gold: Color,
    val goldBright: Color,
    val silver: Color,
    val rule: Color,         // filets et bordures
    val wood: Color,         // étagère
    val accent: Color,       // texte/icône d'action : cuir le jour, or la nuit
    val spines: List<Color>, // dos de reliure, un par collection
    val accents: List<Color>, // même teinte, lisible sur le fond (barres, pourcentages)
)

private val DarkLibrary = LibraryColors(
    paper = Color(0xFF1B140F),
    paperEdge = Color(0xFF0D0907),
    card = Color(0xFF261C15),
    ink = Color(0xFFEFE4CD),
    inkSoft = Color(0xFFB4A389),
    leather = Color(0xFF7E3427),
    leatherDark = Color(0xFF3B140F),
    gold = Color(0xFFD2AD5E),
    goldBright = Color(0xFFEBCF8A),
    silver = Color(0xFFC9C6BF),
    rule = Color(0xFF4D3C2B),
    wood = Color(0xFF3A2516),
    accent = Color(0xFFD2AD5E),
    spines = listOf(Color(0xFF7E3427), Color(0xFF34496A), Color(0xFF45663F), Color(0xFF85593A)),
    accents = listOf(Color(0xFFD27A63), Color(0xFF8FA9D4), Color(0xFF97BC8B), Color(0xFFD3A374)),
)

val LocalLibrary = staticCompositionLocalOf { DarkLibrary }

/** Accès court à la palette depuis n'importe quel composable. */
val lib: LibraryColors
    @Composable get() = LocalLibrary.current

val Playfair = FontFamily(
    Font(R.font.playfair_bold, FontWeight.Bold),
    Font(R.font.playfair_italic, FontWeight.SemiBold, FontStyle.Italic),
)

val Lora = FontFamily(
    Font(R.font.lora_regular, FontWeight.Normal),
    Font(R.font.lora_semibold, FontWeight.SemiBold),
    Font(R.font.lora_italic, FontWeight.Normal, FontStyle.Italic),
)

private fun typography(): Typography {
    val base = Typography()
    fun TextStyle.title() = copy(fontFamily = Playfair, fontWeight = FontWeight.Bold)
    fun TextStyle.body() = copy(fontFamily = Lora)
    return Typography(
        displayLarge = base.displayLarge.title(),
        displayMedium = base.displayMedium.title(),
        displaySmall = base.displaySmall.title(),
        headlineLarge = base.headlineLarge.title(),
        headlineMedium = base.headlineMedium.title(),
        headlineSmall = base.headlineSmall.title(),
        titleLarge = base.titleLarge.title().copy(fontSize = 22.sp),
        titleMedium = base.titleMedium.title().copy(fontSize = 17.sp),
        titleSmall = base.titleSmall.copy(fontFamily = Lora, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
        bodyLarge = base.bodyLarge.body(),
        bodyMedium = base.bodyMedium.body(),
        bodySmall = base.bodySmall.body(),
        labelLarge = base.labelLarge.copy(fontFamily = Lora, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = Lora, fontWeight = FontWeight.SemiBold),
        labelSmall = base.labelSmall.copy(fontFamily = Lora, fontWeight = FontWeight.SemiBold),
    )
}

/** Thème unique : la « bibliothèque de nuit », quel que soit le réglage du téléphone. */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val l = DarkLibrary
    val scheme = darkColorScheme(
        primary = l.gold, onPrimary = l.leatherDark,
        primaryContainer = l.leather, onPrimaryContainer = l.goldBright,
        secondary = l.gold, onSecondary = l.leatherDark,
        secondaryContainer = l.leatherDark, onSecondaryContainer = l.goldBright,
        tertiary = l.spines[2],
        background = l.paper, onBackground = l.ink,
        surface = l.card, onSurface = l.ink,
        surfaceVariant = l.paperEdge, onSurfaceVariant = l.inkSoft,
        surfaceContainer = l.card, surfaceContainerHigh = l.card, surfaceContainerHighest = l.card,
        outline = l.rule, outlineVariant = l.rule,
        inverseSurface = l.leatherDark, inverseOnSurface = l.ink, inversePrimary = l.goldBright,
    )
    CompositionLocalProvider(LocalLibrary provides l) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography(),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(4.dp),
                small = RoundedCornerShape(6.dp),
                medium = RoundedCornerShape(8.dp),
                large = RoundedCornerShape(10.dp),
                extraLarge = RoundedCornerShape(14.dp),
            ),
            content = content,
        )
    }
}

/** Couleur associée à chaque collection, lisible sur le fond de page. */
@Composable
fun sectionColor(index: Int): Color = lib.accents[index % lib.accents.size]
