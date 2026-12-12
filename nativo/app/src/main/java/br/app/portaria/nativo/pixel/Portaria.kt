package br.app.portaria.nativo.pixel

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * A cena da tela inicial: à esquerda a guarita (o controlador olhando as câmeras),
 * à direita o lado de fora com o portão de enrolar e quem está esperando.
 */
class Portaria {
    companion object {
        const val W = 736
        const val H = 520
        private const val ESC = 3          // os bonecos são ampliados 3x
        private const val OX = 376         // onde começa o lado de fora
        private const val GX = OX + 72     // portão (na imagem de fora)
        private const val GY = 94
        private const val PORTA_X = OX + 172
        private const val VEL = 95f
        private val VAGAS = listOf(OX + 96 to 392, OX + 286 to 404, OX + 66 to 492, OX + 270 to 500, OX + 176 to 452)
        private const val TV_X = 264; private const val TV_Y = 133; private const val TV_W = 29; private const val TV_H = 23
    }

    enum class Modo { ESPERA, INDO_VAGA, ENTRANDO, SAINDO_PORTAO, INDO_EMBORA }

    inner class Gente(val id: String, var avatar: Avatar, var x: Float, var y: Float) {
        var modo = Modo.ESPERA
        var dir = 0
        var t = 0f
        var alpha = 1f
        var tx = x; var ty = y
        var vaga = -1
        var pausa = r.nextFloat() * 4f
        var segurando = false
        var fim = false
        val andando get() = abs(tx - x) > 1f || abs(ty - y) > 1f
    }

    private val r = Random(7)
    val gente = ArrayList<Gente>()
    private var abertura = 0f
    private var fechaEm = 0f
    private var segurando = 0
    private var tv = 0f
    private var iniciado = false
    var dentroDaTela = 4

    private val sala get() = Arte.img("cena/sala.png")
    private val fora get() = Arte.img("cena/fora.png")
    private val portao get() = Arte.img("cena/portao.png")

    private fun vagaLivre(): Int {
        val usadas = gente.filter { !it.fim && it.modo in setOf(Modo.ESPERA, Modo.INDO_VAGA) }.map { it.vaga }.toSet()
        return VAGAS.indices.firstOrNull { it !in usadas } ?: -1
    }

    /** Quem está do lado de fora (id, boneco). Só cabem alguns na tela. */
    fun sync(lista: List<Pair<String, Avatar>>) {
        val mostrar = lista.take(VAGAS.size)
        val ids = mostrar.map { it.first }.toSet()
        gente.removeAll { it.id !in ids && it.modo in setOf(Modo.ESPERA, Modo.INDO_VAGA) }
        for ((id, av) in mostrar) {
            val g = gente.firstOrNull { it.id == id }
            if (g != null) { g.avatar = av; continue }
            val v = vagaLivre()
            if (v < 0) continue
            val (vx, vy) = VAGAS[v]
            if (!iniciado) {
                gente.add(Gente(id, av, vx.toFloat(), vy.toFloat()).also { it.vaga = v; it.dir = listOf(0, 1, 2, 3)[r.nextInt(4)] })
            } else {
                // chega andando pela direita
                gente.add(Gente(id, av, (W + 40).toFloat(), vy.toFloat()).also { it.vaga = v; it.modo = Modo.INDO_VAGA; it.tx = vx.toFloat(); it.ty = vy.toFloat() })
            }
        }
        iniciado = true
    }

    /** A pessoa vai até o portão, o portão sobe, ela entra e o portão desce. */
    fun entra(id: String, av: Avatar) {
        val g = gente.firstOrNull { it.id == id } ?: Gente(id, av, (W + 40).toFloat(), 470f).also { gente.add(it) }
        g.modo = Modo.ENTRANDO; g.vaga = -1
        g.tx = PORTA_X.toFloat(); g.ty = 330f
        g.alpha = 1f
    }

    /** A pessoa sai pelo portão e vai embora pela direita. */
    fun sai(id: String, av: Avatar) {
        gente.removeAll { it.id == id }
        val g = Gente(id, av, PORTA_X.toFloat(), 262f)
        g.modo = Modo.SAINDO_PORTAO; g.alpha = 0f; g.dir = 2
        g.tx = PORTA_X.toFloat(); g.ty = 340f
        g.segurando = true; segurando++
        gente.add(g)
    }

    private fun anda(g: Gente, dt: Float, vel: Float = VEL): Boolean {
        val dx = g.tx - g.x; val dy = g.ty - g.y
        val d = hypot(dx, dy)
        if (d < 1.5f) { g.x = g.tx; g.y = g.ty; return true }
        val s = minOf(d, vel * dt)
        g.x += dx / d * s; g.y += dy / d * s
        g.dir = if (abs(dx) > abs(dy)) (if (dx > 0) 3 else 1) else (if (dy > 0) 2 else 0)
        return false
    }

    fun passo(dt: Float) {
        tv += dt
        for (g in gente) {
            g.t += dt
            when (g.modo) {
                Modo.ESPERA -> {
                    g.pausa -= dt
                    if (g.pausa <= 0f) {
                        g.pausa = 3f + r.nextFloat() * 6f
                        if (r.nextInt(3) == 0 && g.vaga >= 0) {
                            val (vx, vy) = VAGAS[g.vaga]
                            g.tx = vx + r.nextInt(-14, 15).toFloat(); g.ty = vy + r.nextInt(-6, 7).toFloat()
                        } else g.dir = listOf(0, 0, 1, 2, 3)[r.nextInt(5)]
                    }
                    if (g.andando) anda(g, dt, 40f)
                }
                Modo.INDO_VAGA -> if (anda(g, dt)) { g.modo = Modo.ESPERA; g.dir = 0 }
                Modo.ENTRANDO -> {
                    if (g.ty >= 300f) {
                        if (anda(g, dt)) {
                            g.dir = 0
                            if (!g.segurando) { g.segurando = true; segurando++ }
                            if (abertura > .85f) { g.ty = 250f }
                        }
                    } else {
                        anda(g, dt, 60f)
                        g.alpha = ((g.y - 250f) / 50f).coerceIn(0f, 1f)
                        if (g.y <= 252f) { g.fim = true }
                    }
                }
                Modo.SAINDO_PORTAO -> {
                    if (abertura > .85f) {
                        g.alpha = (g.alpha + dt * 2.5f).coerceAtMost(1f)
                        if (anda(g, dt, 70f)) {
                            g.modo = Modo.INDO_EMBORA
                            g.tx = (W + 50).toFloat(); g.ty = 470f
                            if (g.segurando) { g.segurando = false; segurando-- }
                        }
                    }
                }
                Modo.INDO_EMBORA -> if (anda(g, dt)) g.fim = true
            }
        }
        for (g in gente) if (g.fim && g.segurando) { g.segurando = false; segurando-- }
        gente.removeAll { it.fim }
        // portão: sobe quando alguém precisa passar, desce depois de um tempinho
        if (segurando > 0) { abertura = (abertura + dt * 0.9f).coerceAtMost(1f); fechaEm = 1.2f }
        else { fechaEm -= dt; if (fechaEm <= 0f) abertura = (abertura - dt * 0.7f).coerceAtLeast(0f) }
    }

    val portaoAberto get() = abertura > 0.01f

    fun desenha(t: Tela, minuto: Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }) {
        t.limpa(0xFF25242C.toInt())
        sala?.let { t.img(it, 0, 0) }
        fora?.let { t.img(it, OX, 0) }
        // tela da TV de câmeras
        val fase = (tv * 7).toInt()
        val rr = Random(fase)
        for (j in 0 until TV_H) for (i in 0 until TV_W) {
            val o = t.px[(TV_Y + j) * t.w + TV_X + i]
            val v = rr.nextInt(10)
            var c = if (j % 2 == 0) C.mix(o, 0xFF2C4A3A.toInt(), .35f) else C.mix(o, 0xFF6FAE7C.toInt(), .18f)
            if (v == 0) c = C.mix(c, 0xFFA8E0A8.toInt(), .5f)
            if (portaoAberto && (fase / 3) % 2 == 0) c = C.mix(c, 0xFF8CF08C.toInt(), .25f)
            t.px[(TV_Y + j) * t.w + TV_X + i] = c
        }
        if ((tv * 1.5f).toInt() % 2 == 0) t.ret(TV_X + 2, TV_Y + 2, 2, 2, 0xFFE04040.toInt())
        // portão: o vão escuro fica na imagem de fora; a porta sobe por cima
        portao?.let { p ->
            val k = (abertura * p.h).toInt().coerceIn(0, p.h)
            if (k < p.h) t.img(p, GX, GY, 0, k, p.w, p.h - k)
        }
        // divisória de metal enferrujado
        t.ret(360, 0, 16, H, 0xFF3A2E2D.toInt()); t.ret(363, 0, 10, H, 0xFF684C40.toInt())
        t.ret(363, 0, 3, H, 0xFF837863.toInt()); t.ret(370, 0, 3, H, 0xFF533F39.toInt())
        var y = 20
        while (y < H) { t.ret(361, y, 14, 6, 0xFF242529.toInt()); t.ret(364, y + 1, 8, 3, 0xFF646862.toInt()); y += 60 }
        // pessoas, de trás para a frente
        for (g in gente.sortedBy { it.y }) {
            val anim = if (g.andando && g.modo != Modo.ESPERA || (g.modo == Modo.ESPERA && g.andando)) Anim.ANDA else Anim.PARADO
            val q = if (anim == Anim.ANDA) 1 + ((g.t * 10).toInt() % 8) else ((g.t * 1.6f).toInt() % 2)
            Boneco.desenha(t, g.avatar, anim, g.dir, q, g.x.toInt(), g.y.toInt(), g.alpha, esc = ESC)
        }
        // de noite o lado de fora fica escuro e azulado (a guarita tem luz própria)
        val noite = when (minuto) { in 0 until 330 -> 1f; in 330 until 420 -> 1f - (minuto - 330) / 90f; in 1080 until 1170 -> (minuto - 1080) / 90f; in 1170..1440 -> 1f; else -> 0f }
        if (noite > 0f) {
            val f = 1f - .42f * noite
            for (yy in 0 until H) for (xx in OX until W) {
                val i = yy * t.w + xx; val c = t.px[i]
                t.px[i] = C.rgb((C.r(c) * f * (1 - .1f * noite)).toInt(), (C.g(c) * f).toInt(), (C.b(c) * f * (1 + .2f * noite)).toInt())
            }
        }
    }
}
