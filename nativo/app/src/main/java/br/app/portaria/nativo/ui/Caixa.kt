package br.app.portaria.nativo.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/** Cores escuras usadas no aviso de baixo. */
object Oliva {
    val borda = Color(0xFF0E0A06)
}

private fun DrawScope.q(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x, y), Size(w, h))

/** Caixa com borda preta grossa e relevo. */
fun Modifier.caixaPixel(base: Color, luz: Color, sombra: Color, px: Float = 3f) = this.drawBehind {
    val p = px.dp.toPx(); val w = size.width; val h = size.height
    q(0f, 0f, w, h, Oliva.borda)
    q(p, p, w - 2 * p, h - 2 * p, base)
    q(p, p, w - 2 * p, p, luz)
    q(p, h - 2 * p, w - 2 * p, p, sombra)
}
