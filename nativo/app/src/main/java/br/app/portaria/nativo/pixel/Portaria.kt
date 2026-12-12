package br.app.portaria.nativo.pixel

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Tela de cima: à esquerda a guarita (o controlador de acesso fica sentado no banco vendo a TV),
 * à direita a entrada da empresa com a cancela e a rua, sem ninguém esperando.
 * Ao marcar uma entrada, a pessoa (ou o carro) vem pela direita; o controlador levanta,
 * aperta o botão verde, a cancela abre, a pessoa entra, ele aperta o vermelho e volta a sentar.
 */
class Portaria : Cena {
    companion object {
        const val W = 736
        const val H = 520
        const val OX = 376                 // onde começa o lado de fora
        private const val ESC = 3          // bonecos ampliados 3x
        private const val VAO = OX + 172f  // meio da pista
        private const val FILA_Y = 326f    // onde se espera a cancela abrir
        private const val DENTRO_Y = 236f  // some lá dentro
        private const val CALCADA_Y = 356f
        private const val RUA_Y = 474f     // faixa da rua por onde o carro vem
        private const val PIVO_X = OX + 293; private const val PIVO_Y = 280
        private const val BRACO = 214
        private val BANCO = 213f to 309f
        private val BOTAO = 296f to 266f
        private val TV = intArrayOf(166, 98, 95, 49)
    }

    override val w = W
    override val h = H
    private val r = Random(5)
    private var tempo = 0f

    // controlador de acesso
    private val guarda = Ator("guarda", null, BANCO.first, BANCO.second).apply { pose = Pose.SENTADO; dir = 0; vel = 110f }
    private var tAperta = 0f
    private var luzVerde = 0f
    private var luzVermelha = 0f
    private var estado = 0          // 0 sentado, 1 indo abrir, 2 no painel com a cancela aberta, 3 fechando/voltando
    private var semNinguem = 0f

    // cancela
    var abertura = 0f
        private set
    private var alvo = 0f

    // quem está passando (pessoas e carros)
    val atores = ArrayList<Ator>()

    /** Quantos estão esperando ou passando pela cancela. */
    private val precisam get() = atores.count { it.papel == "espera" || it.papel == "passa" }

    /** Entrada: vem pela direita (a pé pela calçada, de carro pela rua) e entra. */
    fun entra(id: String, av: Avatar, carro: String? = null) {
        if (atores.any { it.id == id && !it.fim }) return
        val k = atores.count { it.papel == "espera" }
        if (carro == null) {
            val a = Ator(id, av, W + 30f + k * 40f, CALCADA_Y).apply { vel = 95f; papel = "espera" }
            a.roteiro(Vai(VAO + 20f + k * 4f, CALCADA_Y), Vai(VAO + (k % 3 - 1) * 30f, FILA_Y + (k / 3) * 22f), Vira(0),
                Ate { abertura > .95f }, Faz { it.papel = "passa" }, Vai(VAO, DENTRO_Y + 60f), Vai(VAO, DENTRO_Y, 70f),
                Faz { it.papel = ""; it.fim = true })
            atores += a
        } else {
            val c = Ator(id, av, W + 160f, RUA_Y).apply { this.carro = carro; vel = 160f; papel = "espera"; dir = 1 }
            c.roteiro(Vai(VAO, RUA_Y), Vira(0), Vai(VAO, RUA_Y - 20f, 60f), Ate { abertura > .95f }, Faz { it.papel = "passa" },
                Vai(VAO, 330f, 90f), Fade(0f, 2.2f), Faz { it.papel = ""; it.fim = true })
            atores += c
        }
    }

    /** Saída: sai lá de dentro, passa pela cancela e vai embora pela direita. */
    fun sai(id: String, av: Avatar, carro: String? = null) {
        atores.removeAll { it.id == id }
        if (carro == null) {
            val a = Ator(id, av, VAO, DENTRO_Y).apply { vel = 95f; papel = "espera"; alpha = 0f; dir = 2 }
            a.roteiro(Ate { abertura > .95f }, Faz { it.papel = "passa" }, Fade(1f, 3f), Vai(VAO, CALCADA_Y, 80f),
                Faz { it.papel = "" }, Vai(W + 40f, CALCADA_Y), Faz { it.fim = true })
            atores += a
        } else {
            val c = Ator(id, av, VAO, 330f).apply { this.carro = carro; vel = 150f; papel = "espera"; alpha = 0f; dir = 2 }
            c.roteiro(Ate { abertura > .95f }, Faz { it.papel = "passa" }, Fade(1f, 2.5f), Vai(VAO, RUA_Y - 10f, 70f),
                Faz { it.papel = "" }, Vira(3), Vai(VAO + 20f, RUA_Y, 80f), Vai(W + 170f, RUA_Y), Faz { it.fim = true })
            atores += c
        }
    }

    val ocupado get() = atores.isNotEmpty() || estado != 0

    override fun passo(dt: Float) {
        tempo += dt
        luzVerde = (luzVerde - dt).coerceAtLeast(0f); luzVermelha = (luzVermelha - dt).coerceAtLeast(0f)
        for (a in atores) a.passo(dt)
        atores.removeAll { it.fim }
        // cancela sobe e desce devagar
        abertura = if (alvo > abertura) (abertura + dt * .9f).coerceAtMost(alvo) else (abertura - dt * .8f).coerceAtLeast(alvo)
        controlador(dt)
        if (guarda.pose == Pose.APERTANDO) tAperta += dt
        guarda.passo(dt)
    }

    private fun controlador(dt: Float) {
        val precisa = precisam > 0
        when (estado) {
            0 -> if (precisa) {
                estado = 1
                guarda.fila.clear()
                guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = BANCO.second + 14f }, Pausa(.35f),
                    Vai(BOTAO.first - 40f, BOTAO.second + 20f), Vai(BOTAO.first, BOTAO.second), Vira(3),
                    Faz { it.pose = Pose.APERTANDO; tAperta = 0f }, Pausa(.35f),
                    Faz { luzVerde = 1.2f; alvo = 1f }, Pausa(.3f), Faz { it.pose = Pose.EM_PE; estado = 2; semNinguem = 0f })
            }
            2 -> {
                guarda.dir = 3
                semNinguem = if (precisa) 0f else semNinguem + dt
                if (semNinguem > 1.3f && guarda.livre) {
                    estado = 3
                    guarda.roteiro(Faz { it.pose = Pose.APERTANDO; tAperta = 0f }, Pausa(.35f),
                        Faz { luzVermelha = 1.2f; alvo = 0f }, Pausa(.3f), Faz { it.pose = Pose.EM_PE },
                        Ate { abertura <= .02f || precisam > 0 })
                }
            }
            3 -> if (guarda.livre) {
                if (precisam > 0) {
                    // chegou mais alguém enquanto fechava: abre de novo
                    estado = 1
                    guarda.roteiro(Faz { it.pose = Pose.APERTANDO; tAperta = 0f }, Pausa(.35f),
                        Faz { luzVerde = 1.2f; alvo = 1f }, Pausa(.3f), Faz { it.pose = Pose.EM_PE; estado = 2; semNinguem = 0f })
                } else {
                    estado = 4
                    guarda.roteiro(Pausa(.4f), Vai(BOTAO.first - 40f, BOTAO.second + 20f), Vai(BANCO.first, BANCO.second + 14f), Vira(0),
                        Faz { it.pose = Pose.SENTADO; it.y = BANCO.second; it.dir = 0; estado = 0 })
                }
            }
            4 -> if (precisa && guarda.livre.not()) { /* termina de sentar e levanta de novo */ }
        }
    }

    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        t.limpa(0xFF25242C.toInt())
        Arte.img("cena/guarita_sala.png")?.let { t.img(it, 0, 0) }
        Arte.img("cena/guarita_fora.png")?.let { t.img(it, OX, 0) }
        // luzes do painel
        if (luzVerde > 0f) { t.ret(333, 208, 13, 13, 0xFF8CFF96.toInt()); t.elipse(339, 214, 12, 12, 0xFF8CFF96.toInt(), .25f * luzVerde) }
        if (luzVermelha > 0f) { t.ret(333, 228, 13, 13, 0xFFFF8A7A.toInt()); t.elipse(339, 234, 12, 12, 0xFFFF8A7A.toInt(), .25f * luzVermelha) }
        // lado de fora: carros e pessoas na frente/atrás da cancela
        t.recorta(OX, 0, W, H)
        val l = ArrayList<Item>()
        for (a in atores) l.add(Item(a.y) { desenhaAtor(t, a) })
        l.add(Item(PIVO_Y + 6f) { cancela(t) })
        desenhaOrdenado(l)
        // de noite o lado de fora fica escuro e azulado (a guarita tem luz própria)
        val noite = noiteDe(minuto)
        if (noite > 0f) t.noite(OX, 0, W, H, noite)
        t.semRecorte()
        // guarda (na sala)
        t.recorta(0, 0, 360, H)
        desenhaGuarda(t)
        t.semRecorte()
        tv(t)
        // divisória de metal enferrujado
        t.ret(360, 0, 16, H, 0xFF3A2E2D.toInt()); t.ret(363, 0, 10, H, 0xFF684C40.toInt())
        t.ret(363, 0, 3, H, 0xFF837863.toInt()); t.ret(370, 0, 3, H, 0xFF533F39.toInt())
        var y = 20
        while (y < H) { t.ret(361, y, 14, 6, 0xFF242529.toInt()); t.ret(364, y + 1, 8, 3, 0xFF646862.toInt()); y += 60 }
    }

    private fun desenhaAtor(t: Tela, a: Ator) {
        if (a.alpha <= .01f) return
        val x = a.x.toInt(); val y = a.y.toInt()
        val c = a.carro
        if (c != null) {
            val nome = when (a.dir) { 0 -> "costas"; 2 -> "frente"; else -> "lado" }
            Arte.img("cena/carros/${c}_$nome.png")?.let { im ->
                t.sombra(x, y - 4, im.w * ESC / 2 - 6, 10, .35f * a.alpha)
                t.imgEsc(im, x - im.w * ESC / 2, y - im.h * ESC + 4, 0, 0, im.w, im.h, ESC, flip = a.dir == 1, alpha = a.alpha)
            }
            return
        }
        val av = a.av ?: return
        if (a.pose == Pose.ANDANDO) Boneco.desenha(t, av, Anim.ANDA, a.dir, 1 + ((a.andou / 10f).toInt() % 8), x, y, a.alpha, esc = ESC)
        else Boneco.desenha(t, av, Anim.PARADO, a.dir, ((a.t * 1.4f).toInt() % 2), x, y, a.alpha, esc = ESC)
    }

    /** Braço da cancela, listrado, girando em volta do pivô. */
    private fun cancela(t: Tela) {
        val ang = abertura * 1.45f
        val cx = -cos(ang); val cy = -sin(ang)
        val k = 0xFF141116.toInt()
        val ex = PIVO_X + (cx * BRACO).toInt(); val ey = PIVO_Y + (cy * BRACO).toInt()
        t.linha(PIVO_X, PIVO_Y, ex, ey, k, 12)
        var i = 0
        while (i < BRACO - 2) {
            val x0 = PIVO_X + (cx * i).toInt(); val y0 = PIVO_Y + (cy * i).toInt()
            val cor = if ((i / 24) % 2 == 0) 0xFFD23A30.toInt() else 0xFFEEE8DA.toInt()
            t.ret(x0 - 4, y0 - 4, 9, 9, cor)
            t.ret(x0 - 4, y0 - 4, 9, 2, C.mix(cor, 0xFFFFFFFF.toInt(), .35f))
            i += 2
        }
        // ponta com refletor
        t.ret(ex - 3, ey - 3, 6, 6, 0xFFF0C040.toInt())
        // tampa do pivô
        t.elipse(PIVO_X, PIVO_Y, 7, 7, k); t.elipse(PIVO_X, PIVO_Y, 5, 5, 0xFF78787E.toInt())
    }

    private fun desenhaGuarda(t: Tela) {
        val g = guarda
        val x = g.x.toInt(); val y = g.y.toInt()
        fun folha(n: String) = Arte.img("cena/guarda/$n.png")
        when (g.pose) {
            Pose.SENTADO -> folha("sit")?.let { t.imgEsc(it, x - 32 * ESC, y - 58 * ESC, 2 * 64, g.dir * 64, 64, 64, ESC) }
            Pose.ANDANDO -> folha("walk")?.let {
                t.sombra(x, y - 3, 27, 9, .3f)
                t.imgEsc(it, x - 32 * ESC, y - 62 * ESC, (1 + (g.andou / 10f).toInt() % 8) * 64, g.dir * 64, 64, 64, ESC)
            }
            Pose.APERTANDO -> folha("thrust")?.let {
                t.sombra(x, y - 3, 27, 9, .3f)
                val q = (tAperta * 12f).toInt().coerceIn(0, 6)
                t.imgEsc(it, x - 32 * ESC, y - 62 * ESC, q * 64, g.dir * 64, 64, 64, ESC)
            }
            Pose.EM_PE -> folha("idle")?.let {
                t.sombra(x, y - 3, 27, 9, .3f)
                t.imgEsc(it, x - 32 * ESC, y - 62 * ESC, ((tempo * 1.4f).toInt() % 2) * 64, g.dir * 64, 64, 64, ESC)
            }
        }
    }

    /** A TV mostra 4 câmeras ao vivo (a cancela, a rua, a calçada e a guarita). */
    private fun tv(t: Tela) {
        val (tx, ty, tw, th) = TV.toList()
        val cw = (tw - 1) / 2; val ch = (th - 1) / 2
        val vistas = listOf(
            intArrayOf(OX + 40, 60, 280, 290), intArrayOf(OX, 380, 360, 140),
            intArrayOf(OX + 120, 300, 240, 120), intArrayOf(0, 60, 360, 380),
        )
        val src = t.px
        val buf = IntArray(cw * ch)
        for ((i, v) in vistas.withIndex()) {
            val x0 = tx + (i % 2) * (cw + 1); val y0 = ty + (i / 2) * (ch + 1)
            for (j in 0 until ch) for (k in 0 until cw) {
                val sx = v[0] + k * v[2] / cw; val sy = v[1] + j * v[3] / ch
                buf[j * cw + k] = src[sy.coerceIn(0, H - 1) * W + sx.coerceIn(0, W - 1)]
            }
            for (j in 0 until ch) for (k in 0 until cw) {
                val c = buf[j * cw + k]
                val lum = (C.r(c) * 3 + C.g(c) * 5 + C.b(c) * 2) / 10
                val f = if (j % 2 == 1) .78f else 1f
                fun m(q: Int) = ((lum + (q - lum) * .45f) * f).toInt().coerceIn(0, 255)
                t.px[(y0 + j) * W + x0 + k] = C.rgb(m(C.r(c)), (m(C.g(c)) + 8).coerceAtMost(255), m(C.b(c)))
            }
            if ((tempo * 1.5f).toInt() % 2 == 0) t.ret(x0 + cw - 4, y0 + 2, 2, 2, 0xFFFF4040.toInt())
        }
        // reflexo
        for (j in 0 until th) t.ponto(tx + 8 + j / 2, ty + j, 0xFFFFFFFF.toInt(), .06f)
    }
}
