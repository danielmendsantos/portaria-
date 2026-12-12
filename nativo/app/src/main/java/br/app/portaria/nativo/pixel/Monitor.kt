package br.app.portaria.nativo.pixel

import kotlin.random.Random

/** Só a sala do controlador, para ver ampliada. A cena anda junto com a da tela inicial. */
class SalaAmpliada(private val g: Guarita) : Cena {
    override val w = Guarita.SALA - 4
    override val h = Guarita.H
    private val tudo = Tela(Guarita.W, Guarita.H)

    override fun passo(dt: Float) {}

    override fun desenha(t: Tela, minuto: Int) {
        g.desenha(tudo, minuto)
        for (y in 0 until h) System.arraycopy(tudo.px, y * tudo.w, t.px, y * w, w)
    }
}

/**
 * Uma câmera em tela cheia, com cara de câmera de segurança: imagem esverdeada,
 * linhas, chiado e uma faixa clara passando de vez em quando.
 */
class CameraCheia(private val g: Guarita, private val predio: Predio? = null) : Cena {
    override val w = 200
    override val h = 150
    var qual = 0
    private val tudo = Tela(Guarita.W, Guarita.H)
    private val dentro = Tela(Predio.W, Predio.H)

    /** As câmeras da portaria e, depois, uma em cada andar do prédio. */
    val total get() = Guarita.CAMERAS.size + (predio?.andares?.size ?: 0)
    fun doPredio(i: Int) = i >= Guarita.CAMERAS.size
    fun nome(i: Int): String = if (!doPredio(i)) Guarita.CAMERAS[i].nome else predio!!.andares[i - Guarita.CAMERAS.size].nome
    private val r = Random(7)
    private var quadro = 0

    override fun passo(dt: Float) {}

    override fun desenha(t: Tela, minuto: Int) {
        quadro++
        val q = qual.mod(total)
        val fonte: Tela; val a: IntArray
        if (doPredio(q)) {
            predio!!.andares[q - Guarita.CAMERAS.size].desenha(dentro, minuto)
            fonte = dentro; a = intArrayOf(0, 0, Predio.W, Predio.H)
        } else {
            g.desenha(tudo, minuto)
            fonte = tudo; a = Guarita.CAMERAS[q].area
        }
        val faixa = ((g.tempoCena * 22f) % (h + 40)).toInt() - 20      // faixa clara descendo
        for (y in 0 until h) {
            val sy = (a[1] + y * a[3] / h).coerceIn(0, fonte.h - 1)
            val linha = if (y % 2 == 1) .78f else 1f
            val naFaixa = if (y in faixa until faixa + 6) 1.25f else 1f
            // de vez em quando a linha treme para o lado
            val treme = if (r.nextInt(90) == 0) r.nextInt(-3, 4) else 0
            for (x in 0 until w) {
                val sx = (a[0] + (x + treme) * a[2] / w).coerceIn(0, fonte.w - 1)
                val c = fonte.px[sy * fonte.w + sx]
                val lum = (C.r(c) * 3 + C.g(c) * 5 + C.b(c) * 2) / 10
                // canto mais escuro (vinheta)
                val dx = (x - w / 2f) / (w / 2f); val dy = (y - h / 2f) / (h / 2f)
                val vin = 1f - .35f * (dx * dx + dy * dy).coerceAtMost(1.4f)
                val chiado = r.nextInt(-22, 23)
                val v = ((lum * .85f + 18) * linha * naFaixa * vin + chiado).toInt()
                t.px[y * w + x] = C.rgb((v * .78f).toInt().coerceIn(0, 255), (v + 8).coerceIn(0, 255), (v * .82f).toInt().coerceIn(0, 255))
            }
        }
        // pontinhos de chiado mais fortes
        repeat(60) { t.px[r.nextInt(w * h)] = if (r.nextBoolean()) 0xFFE8FFE8.toInt() else 0xFF0A140A.toInt() }
    }
}
