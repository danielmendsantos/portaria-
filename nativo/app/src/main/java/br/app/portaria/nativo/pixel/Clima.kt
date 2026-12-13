package br.app.portaria.nativo.pixel

import kotlin.math.max
import kotlin.math.min

/** Como está a luz lá fora num minuto do dia: escuridão, cor do céu e postes. */
class Luz(val escuro: Float, val r: Float, val g: Float, val b: Float, val postes: Float)

private fun rampa(m: Int, a: Int, b: Int) = ((m - a).toFloat() / (b - a)).coerceIn(0f, 1f)
private fun mistura(a: Float, b: Float, k: Float) = a + (b - a) * k

/**
 * Madrugada (0h–5h): breu total, só os postes. Amanhecer (5h–7h). Dia. Entardecer (16h30–18h30): alaranjado. Noite (18h30–24h): escuro com postes.
 */
fun luzDe(minuto: Int): Luz {
    val m = minuto.mod(1440)
    val escuro = when {
        m < 300 -> 1f                                        // madrugada
        m < 420 -> 1f - rampa(m, 300, 420)                   // amanhecer
        m < 990 -> 0f                                        // dia
        m < 1110 -> rampa(m, 990, 1110) * .7f                // entardecer
        else -> mistura(.7f, .82f, rampa(m, 1110, 1260))     // noite (vai ficando mais escuro)
    }
    var r = 1f; var g = 1f; var b = 1f
    // amanhecer rosado e entardecer alaranjado
    val dourado = when { m in 300 until 450 -> 1f - kotlin.math.abs(m - 390) / 60f; m in 960 until 1140 -> 1f - kotlin.math.abs(m - 1060) / 80f; else -> 0f }.coerceIn(0f, 1f)
    r *= 1f + .14f * dourado; g *= 1f - .02f * dourado; b *= 1f - .2f * dourado
    // de noite tudo puxa para o azul
    r = mistura(r, .78f, escuro); g = mistura(g, .88f, escuro); b = mistura(b, 1.18f, escuro)
    val postes = when { m < 330 -> 1f; m < 400 -> 1f - rampa(m, 330, 400); m < 1050 -> 0f; else -> rampa(m, 1050, 1110) }
    return Luz(escuro, r, g, b, postes)
}

/** Aplica a luz do céu num retângulo: [forca] 1 = área de fora inteira. */
fun Tela.ceu(ax: Int, ay: Int, bx: Int, by: Int, l: Luz, forca: Float = 1f) {
    val claro = 1f - .8f * l.escuro * forca
    val fr = mistura(1f, l.r, forca) * claro; val fg = mistura(1f, l.g, forca) * claro; val fb = mistura(1f, l.b, forca) * claro
    if (fr == 1f && fg == 1f && fb == 1f) return
    for (yy in max(0, ay) until min(h, by)) for (xx in max(0, ax) until min(w, bx)) {
        val i = yy * w + xx; val c = px[i]
        px[i] = C.rgb((C.r(c) * fr).toInt().coerceIn(0, 255), (C.g(c) * fg).toInt().coerceIn(0, 255), (C.b(c) * fb).toInt().coerceIn(0, 255))
    }
}
