package br.app.portaria.nativo.pixel

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * O tempo lá fora agora (vem da internet, pela localização do celular) e o que ele muda nas cenas:
 * chuva, nuvens, frio, tempestade com raios. Só as áreas de fora mudam; dentro do prédio continua igual.
 */
object Clima {
    /** 0 sem chuva; 0,25 garoa; 0,5 chuva; 1 chuva forte. */
    var chuva = 0f
    /** 0 céu limpo, 1 encoberto. */
    var nuvens = 0f
    /** Temperatura em °C (null = ainda não sabe). */
    var temperatura: Float? = null
    /** Tempestade com raios agora (ou alerta oficial de tempestade valendo). */
    var tempestade = false

    // relâmpagos
    var t = 0f; private set
    private var proximo = 4f
    private var flash = 0f
    private val r = Random(3)
    private var trovao = 0f

    /** Clarão do relâmpago agora (0..1). */
    val clarao get() = flash

    fun passo(dt: Float) {
        t += dt
        flash = max(0f, flash - dt * 4.5f)
        // o trovão chega um pouquinho depois do clarão (dentro do prédio, mais baixo)
        if (trovao > 0f) { trovao -= dt; if (trovao <= 0f) Som.toca("trovao", volume = if (Som.laFora) 1f else .4f) }
        if (!tempestade) return
        proximo -= dt
        if (proximo <= 0f) {
            flash = 1f
            if (trovao <= 0f) trovao = .5f + r.nextFloat() * 1.5f
            // às vezes vem um segundo clarão logo depois
            proximo = if (r.nextInt(3) == 0) .25f else 5f + r.nextFloat() * 9f
        }
    }

    val frio get() = (temperatura ?: 22f) < 16f
    val sol get() = chuva <= 0f && nuvens < .45f

    /** Limpa (para os testes). */
    fun zera() { chuva = 0f; nuvens = 0f; temperatura = null; tempestade = false; flash = 0f; proximo = 4f }
    /** Força um clarão (para os testes). */
    fun relampago() { flash = 1f }
}

/** Como está a luz lá fora num minuto do dia: escuridão, cor do céu e postes. */
class Luz(val escuro: Float, val r: Float, val g: Float, val b: Float, val postes: Float)

private fun rampa(m: Int, a: Int, b: Int) = ((m - a).toFloat() / (b - a)).coerceIn(0f, 1f)
private fun mistura(a: Float, b: Float, k: Float) = a + (b - a) * k

/**
 * Madrugada (0h–5h): breu total, só os postes. Amanhecer (5h–7h). Dia: ensolarado, frio ou nublado,
 * conforme o tempo. Entardecer (16h30–18h30): alaranjado. Noite (18h30–24h): escuro com postes.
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
    // cor do dia conforme o tempo
    var r = 1f; var g = 1f; var b = 1f
    when {
        Clima.chuva > 0f || Clima.nuvens > .7f -> { val k = max(Clima.chuva, Clima.nuvens - .3f).coerceIn(0f, 1f); r = 1f - .16f * k; g = 1f - .13f * k; b = 1f - .06f * k }
        Clima.frio -> { r = .93f; g = .98f; b = 1.08f }
        Clima.sol -> { r = 1.07f; g = 1.03f; b = .93f }
    }
    // amanhecer rosado e entardecer alaranjado
    val dourado = when { m in 300 until 450 -> 1f - kotlin.math.abs(m - 390) / 60f; m in 960 until 1140 -> 1f - kotlin.math.abs(m - 1060) / 80f; else -> 0f }.coerceIn(0f, 1f) *
        (if (Clima.chuva > 0f) .3f else 1f)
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

/** Pingos de chuva caindo (inclinados) e respingos no chão, só dentro do retângulo. */
fun Tela.chuva(ax: Int, ay: Int, bx: Int, by: Int, intensidade: Float, tempo: Float, chaoDe: Int = ay) {
    if (intensidade <= 0f) return
    val aw = bx - ax; val ah = by - ay
    val n = (aw * ah * intensidade / 90f).toInt().coerceAtLeast(6)
    val cor = 0xFFC8DCF0.toInt()
    for (i in 0 until n) {
        val h1 = (i * 7919 + 13) % 997 / 997f
        val h2 = (i * 104729 + 71) % 991 / 991f
        val vel = 150f + h2 * 70f
        val y = ay + ((h1 * ah + tempo * vel) % ah)
        val x = ax + ((h2 * aw + (y - ay) * .35f) % aw)
        val len = 3 + (h1 * 3).toInt()
        for (k in 0 until len) ponto((x - k * .35f).toInt(), y.toInt() - k, cor, .55f)
    }
    // respingos no chão
    val m = (aw * intensidade / 6f).toInt()
    for (i in 0 until m) {
        val fase = (tempo * 3f + i * .37f) % 1f
        if (fase > .25f) continue
        val sx = ax + ((i * 6151 + (tempo * 3f + i * .37f).toInt() * 211) % aw)
        val sy = chaoDe + ((i * 3571 + (tempo * 3f + i * .37f).toInt() * 97) % max(1, by - chaoDe))
        ponto(sx - 1, sy, cor, .5f); ponto(sx + 1, sy, cor, .5f); ponto(sx, sy - 1, cor, .35f)
    }
}

/** Clarão do relâmpago. */
fun Tela.clarao(ax: Int, ay: Int, bx: Int, by: Int, k: Float) {
    if (k <= 0f) return
    for (yy in max(0, ay) until min(h, by)) for (xx in max(0, ax) until min(w, bx)) ponto(xx, yy, 0xFFF4F6FF.toInt(), k * .55f)
}
