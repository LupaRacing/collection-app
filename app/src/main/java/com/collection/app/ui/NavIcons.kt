package com.collection.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Taille commune des icônes de la barre du bas (pièces comprises), pour qu'elles soient alignées. */
val NavIconSize = 26.dp

/** Métal d'une section 2 € : argent pour les courantes, or pour les commémoratives. */
enum class Metal(val light: Color, val mid: Color, val dark: Color) {
    SILVER(Color(0xFFF2F3F5), Color(0xFFBFC3CA), Color(0xFF7C818A)),
    GOLD(Color(0xFFF3D98C), Color(0xFFD2AD5E), Color(0xFF8A6A22)),
}

/** Matrice qui passe la photo en niveaux de gris puis la teinte (r, g, b) : argent ou or. */
private fun metalMatrix(r: Float, g: Float, b: Float): ColorFilter {
    val lum = floatArrayOf(0.299f, 0.587f, 0.114f)
    fun row(k: Float) = floatArrayOf(lum[0] * k, lum[1] * k, lum[2] * k, 0f, 0f)
    return ColorFilter.colorMatrix(ColorMatrix(row(r) + row(g) + row(b) + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
}

private val silverFilter = metalMatrix(1.0f, 1.02f, 1.08f)
private val goldFilter = metalMatrix(1.10f, 0.86f, 0.42f)

/**
 * Face commune d'une vraie pièce de 2 € (photo BCE), teintée argent ou or,
 * estompée quand l'onglet n'est pas actif.
 */
@Composable
fun NavCoin(metal: Metal, selected: Boolean) {
    val context = LocalContext.current
    val bitmap = remember { CoinImages.bitmap(context, "coins/common_2euro.webp") }
    val alpha = if (selected) 1f else 0.65f
    if (bitmap == null) return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        colorFilter = if (metal == Metal.SILVER) silverFilter else goldFilter,
        modifier = Modifier
            .size(NavIconSize)
            .clip(CircleShape)
            .scale(1.04f)
            .alpha(alpha),
    )
}

/** Livre ouvert (tracé Material « menu_book »). */
val OpenBookIcon: ImageVector = ImageVector.Builder(
    name = "OpenBook", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(
        "M21,5c-1.11,-0.35 -2.33,-0.5 -3.5,-0.5c-1.95,0 -4.05,0.4 -5.5,1.5c-1.45,-1.1 -3.55,-1.5 -5.5,-1.5" +
            "S2.45,4.9 1,6v14.65c0,0.25 0.25,0.5 0.5,0.5c0.1,0 0.15,-0.05 0.25,-0.05C3.1,20.45 5.05,20 6.5,20" +
            "c1.95,0 4.05,0.4 5.5,1.5c1.35,-0.85 3.8,-1.5 5.5,-1.5c1.65,0 3.35,0.3 4.75,1.05c0.1,0.05 0.15,0.05 0.25,0.05" +
            "c0.25,0 0.5,-0.25 0.5,-0.5V6C22.4,5.55 21.75,5.25 21,5zM21,18.5c-1.1,-0.35 -2.3,-0.5 -3.5,-0.5" +
            "c-1.7,0 -4.15,0.65 -5.5,1.5V8c1.35,-0.85 3.8,-1.5 5.5,-1.5c1.2,0 2.4,0.15 3.5,0.5V18.5z",
    ),
    fill = SolidColor(Color.Black),
).build()
