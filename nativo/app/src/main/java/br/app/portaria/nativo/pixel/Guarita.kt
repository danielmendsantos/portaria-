package br.app.portaria.nativo.pixel

import kotlin.random.Random

/** Quem aparece na tela inicial esperando lá fora. */
class Esperando(val id: String, val av: Avatar, val carro: String?)

/**
 * Tela inicial: à esquerda a sala do controlador de acesso (ele fica sentado vendo as câmeras,
 * levanta, vai até o botão e abre o portão); à direita um pedaço da rua com quem está esperando.
 */
class Guarita : Cena {
    companion object {
        const val W = 360
        const val H = 252
        const val SALA = 156                 // largura da sala + parede
        const val RUA_X = 78                 // pedaço da rua que aparece
        private val CADEIRA = 74f to 100f
        private val BOTAO_EM = 127f to 106f
        // lugares de espera na calçada (coordenadas da rua)
        private val VAGAS_PE = listOf(100f to 140f, 248f to 138f, 122f to 154f, 268f to 154f, 96f to 162f, 240f to 160f)
        private val FILA_CARRO = listOf(Rua.GX to 214f, Rua.GX to 252f)

        class Camera(val nome: String, val area: IntArray)
        /** O que cada câmera mostra (x, y, largura, altura na cena), na ordem dos quadrinhos da TV. */
        val CAMERAS = listOf(
            Camera("PORTÃO", intArrayOf(SALA + 24, 64, 156, 117)),
            Camera("PÁTIO", intArrayOf(SALA, 0, W - SALA, 153)),
            Camera("CALÇADA ESQUERDA", intArrayOf(SALA, 104, 120, 90)),
            Camera("CALÇADA DIREITA", intArrayOf(W - 120, 104, 120, 90)),
            Camera("RUA", intArrayOf(SALA, 150, 136, 102)),
            Camera("GUARITA", intArrayOf(0, 60, SALA, 117)),
        )
    }

    override val w = W
    override val h = H
    val rua = Rua(auto = false)
    private val r = Random(11)
    private var iniciado = false
    private var tempo = 0f
    private var botaoAceso = 0f

    // o controlador de acesso
    private val guarda = Ator("guarda", null, CADEIRA.first, CADEIRA.second).apply { pose = Pose.SENTADO; dir = 0; vel = 34f }
    private var passeio = 25f + r.nextFloat() * 30f
    private var tAperta = 0f
    /** Roupa, cabelo e acessórios do controlador (vem dos dados). */
    var visual: Avatar = Avatar.CONTROLADOR
    val tempoCena get() = tempo
    /** Onde estão os pés do controlador (coordenadas da sala). */
    val guardaX get() = guarda.x
    val guardaY get() = guarda.y
    /** Retângulo da TV das câmeras na sala: x, y, largura, altura. */
    fun tv(): IntArray = pt("tv")

    private val info by lazy { Arte.json("cena/sala.json") }
    private fun pt(k: String): IntArray = info.optJSONArray(k)?.let { a -> IntArray(a.length()) { a.getInt(it) } } ?: IntArray(4)

    /** Atualiza quem está lá fora e quem está dentro de carro (carros no pátio). */
    fun sync(fora: List<Esperando>, dentroDeCarro: List<Pair<String, String>>) {
        rua.syncVagas(dentroDeCarro)
        val carros = fora.filter { it.carro != null }.take(FILA_CARRO.size)
        val ape = fora.filter { it !in carros }.take(VAGAS_PE.size)
        val mostrar = (carros + ape).map { it.id }.toSet()
        rua.atores.removeAll { it.papel == "espera" && it.id !in mostrar }
        for (e in carros) {
            if (rua.ator(e.id) != null) continue
            val livre = FILA_CARRO.indices.firstOrNull { i -> rua.atores.none { it.papel == "espera" && it.carro != null && it.spot == i } } ?: continue
            val (fx, fy) = FILA_CARRO[livre]
            val a = Ator(e.id, e.av, fx, fy).apply { carro = e.carro; papel = "espera"; spot = livre; dir = 0; vel = 40f }
            if (iniciado) { a.x = Rua.W + 60f; a.y = Rua.FAIXA_ESQ; a.dir = 1; a.roteiro(Vai(fx + 30f, Rua.FAIXA_ESQ), Vai(fx, fy), Vira(0)) }
            rua.atores.add(a)
        }
        for (e in ape) {
            if (rua.ator(e.id) != null) continue
            val livre = VAGAS_PE.indices.firstOrNull { i -> rua.atores.none { it.papel == "espera" && it.carro == null && it.spot == i } } ?: continue
            val (vx, vy) = VAGAS_PE[livre]
            val a = Ator(e.id, e.av, vx, vy).apply { papel = "espera"; spot = livre; dir = listOf(0, 0, 1, 3)[r.nextInt(4)]; timer = r.nextFloat() * 5f; vel = 30f }
            if (iniciado) { a.x = Rua.W + 30f; a.y = 150f; a.roteiro(Vai(vx, vy), Vira(0)) }
            rua.atores.add(a)
        }
        iniciado = true
    }

    /** ENTRAR: a pessoa (a pé ou de carro) vai até o portão; o controlador abre. */
    fun entra(id: String, av: Avatar, carro: String?) {
        val ant = rua.ator(id)
        if (carro != null) {
            val a = if (ant?.carro != null) ant else {
                ant?.let { rua.atores.remove(it) }
                Ator(id, av, Rua.W + 60f, Rua.FAIXA_ESQ).apply { this.carro = carro; dir = 1; rua.atores.add(this); roteiro(Vai(Rua.GX + 20f, Rua.FAIXA_ESQ), Vai(Rua.GX, 214f)) }
            }
            a.papel = "entrando"; a.spot = -1; a.carro = carro
            rua.roteiroEntraDeCarro(a)
        } else {
            val a = if (ant != null && ant.carro == null) ant else {
                ant?.let { rua.atores.remove(it) }
                Ator(id, av, Rua.W + 30f, 150f).apply { rua.atores.add(this) }
            }
            a.papel = "entrando"; a.spot = -1; a.pose = Pose.EM_PE
            rua.roteiroEntraAPe(a)
        }
    }

    override fun passo(dt: Float) {
        tempo += dt
        botaoAceso = (botaoAceso - dt).coerceAtLeast(0f)
        rua.passo(dt)
        // quem espera fica se mexendo um pouquinho
        for (a in rua.atores) if (a.papel == "espera" && a.livre && a.carro == null) {
            a.timer -= dt
            if (a.timer <= 0f) {
                a.timer = 3f + r.nextFloat() * 6f
                val (vx, vy) = VAGAS_PE[a.spot.coerceIn(0, VAGAS_PE.size - 1)]
                when (r.nextInt(4)) {
                    0 -> a.roteiro(Vai(vx + r.nextInt(-8, 9), vy + r.nextInt(-4, 5), 18f), Vira(0))
                    else -> a.dir = listOf(0, 0, 0, 1, 2, 3)[r.nextInt(6)]
                }
            }
        }
        // carro da fila de trás anda para a frente quando a da frente vaga
        val frente = rua.atores.any { it.papel == "espera" && it.carro != null && it.spot == 0 } ||
            rua.atores.any { it.papel == "entrando" && it.carro != null && it.y > 180f }
        if (!frente) rua.atores.firstOrNull { it.papel == "espera" && it.carro != null && it.spot == 1 && it.livre }?.let {
            it.spot = 0; it.roteiro(Vai(FILA_CARRO[0].first, FILA_CARRO[0].second, 26f), Vira(0))
        }
        controlador(dt)
        guarda.passo(dt)
    }

    private fun controlador(dt: Float) {
        if (guarda.pose == Pose.APERTANDO) tAperta += dt
        val pedindo = rua.querAbrir && !rua.liberado
        if (pedindo && guarda.dados != 1) {
            // larga o que estiver fazendo e vai apertar o botão
            guarda.fila.clear(); guarda.dados = 1
            if (guarda.pose == Pose.SENTADO) guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = CADEIRA.second + 6f }, Pausa(.3f))
            else if (guarda.y > 114f) guarda.roteiro(Vai(40f, 120f), Vai(74f, 110f))
            guarda.roteiro(
                Vai(BOTAO_EM.first, BOTAO_EM.second), Vira(3), Faz { it.pose = Pose.APERTANDO; tAperta = 0f }, Pausa(.5f),
                Faz { rua.abrir(); botaoAceso = 1.5f }, Pausa(.4f), Faz { it.pose = Pose.EM_PE; it.dados = 2 }, Pausa(.6f),
            )
            return
        }
        if (!guarda.livre) return
        if (guarda.dados == 2) {
            // fica de pé olhando enquanto a pessoa passa; depois volta a sentar
            if (rua.querAbrir || rua.abertura > 0f) { guarda.dir = 3; return }
            guarda.dados = 0
            guarda.roteiro(Pausa(.5f), Vai(CADEIRA.first, CADEIRA.second + 6f), Vira(0), Faz { it.y = CADEIRA.second; it.pose = Pose.SENTADO; it.dir = 0 })
            passeio = 30f + r.nextFloat() * 50f
            return
        }
        if (guarda.dados == 1) { guarda.dados = 2; return }
        if (guarda.pose != Pose.SENTADO) return
        passeio -= dt
        if (passeio > 0f) return
        passeio = 40f + r.nextFloat() * 60f
        val volta = arrayOf(Vai(CADEIRA.first, CADEIRA.second + 6f), Vira(0), Faz { it.y = CADEIRA.second; it.pose = Pose.SENTADO; it.dir = 0 })
        guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = CADEIRA.second + 6f }, Pausa(.3f))
        when (r.nextInt(3)) {
            0 -> guarda.roteiro(Vai(36f, 88f), Vira(1), Pausa(3.5f), Vai(60f, 104f))                            // água
            1 -> guarda.roteiro(Vai(40f, 120f), Vai(48f, 146f), Vira(3), Pausa(4f), Vai(40f, 120f))              // café
            else -> guarda.roteiro(Vai(40f, 120f), Vai(50f, 214f), Vira(1), Pausa(4f), Vai(40f, 120f))          // cachorro
        }
        guarda.roteiro(*volta)
    }

    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        t.limpa(0xFF2B2D35.toInt())
        // ---- lado de fora
        rua.desenha(t, SALA - RUA_X, SALA, W, minuto)
        // ---- sala
        t.recorta(0, 0, SALA, H)
        Arte.img("cena/sala.png")?.let { t.img(it, 0, 0) }
        val rel = pt("relogio"); t.relogio(rel[0], rel[1], 4, minuto)
        if ((tempo * 1.2f).toInt() % 2 == 0) { val l = pt("luz_tel"); t.ponto(l[0], l[1], 0xFFFF6060.toInt()) }
        val b = pt("botao")
        val aceso = botaoAceso > 0f
        t.ret(b[0], b[1], 4, 4, if (aceso) 0xFF7CFF8A.toInt() else 0xFF2E8A40.toInt())
        if (aceso) t.ret(b[0] - 1, b[1] - 1, 6, 6, 0xFF7CFF8A.toInt(), .35f)
        val l = ArrayList<Item>()
        val (cx, cy) = CADEIRA
        if (guarda.pose == Pose.SENTADO) {
            Arte.img("cena/cadeira_costas.png")?.let { c -> l.add(Item(cy + 1f) { t.img(c, cx.toInt() - 10, cy.toInt() - 20) }) }
        } else Arte.img("cena/cadeira_vazia.png")?.let { c -> l.add(Item(cy - 1f) { t.img(c, cx.toInt() - 10, cy.toInt() - 20) }) }
        l.add(Item(guarda.y) { desenhaGuarda(t) })
        val cao = pt("cao")
        Arte.img("cena/cao${(tempo / 1.3f).toInt() % 2}.png")?.let { c -> l.add(Item(cao[1] + 4f) { t.img(c, cao[0] - 15, cao[1] - 12) }) }
        Arte.img("cena/planta.png")?.let { p -> l.add(Item(246f) { t.img(p, 1, 246 - 33) }) }
        desenhaOrdenado(l)
        // zzz do cachorro
        val z = (tempo % 3f) / 3f
        t.ret(cao[0] - 10 + (z * 6).toInt(), cao[1] - 12 - (z * 10).toInt(), 3, 1, 0xFFFFFFFF.toInt(), 1f - z)
        t.ret(cao[0] - 9 + (z * 6).toInt(), cao[1] - 11 - (z * 10).toInt(), 1, 1, 0xFFFFFFFF.toInt(), 1f - z)
        t.ret(cao[0] - 10 + (z * 6).toInt(), cao[1] - 10 - (z * 10).toInt(), 3, 1, 0xFFFFFFFF.toInt(), 1f - z)
        t.semRecorte()
        cameras(t)
    }

    private fun desenhaGuarda(t: Tela) {
        val g = guarda
        val x = g.x.toInt(); val y = g.y.toInt()
        when (g.pose) {
            Pose.SENTADO -> Boneco.desenha(t, visual, Anim.SENTA, g.dir, 2, x, y + 4, sombra = false)
            Pose.ANDANDO -> Boneco.desenha(t, visual, Anim.ANDA, g.dir, 1 + (g.andou / 3.6f).toInt() % 8, x, y)
            Pose.APERTANDO -> Boneco.desenha(t, visual, Anim.APERTA, g.dir, (tAperta * 12f).toInt().coerceIn(0, 6), x, y)
            Pose.EM_PE -> Boneco.desenha(t, visual, Anim.PARADO, g.dir, (tempo * 1.4f).toInt() % 2, x, y)
        }
    }

    /** TV com 6 câmeras: cada quadrinho mostra um pedaço da cena ao vivo. */
    private fun cameras(t: Tela) {
        val tv = pt("tv")
        val tx = tv[0]; val ty = tv[1]; val tw = tv[2]; val th = tv[3]
        val cw = (tw - 2) / 3; val ch = (th - 1) / 2
        val vistas = CAMERAS.map { it.area }
        val src = t.px.copyOf()
        for ((i, v) in vistas.withIndex()) {
            val x0 = tx + (i % 3) * (cw + 1); val y0 = ty + (i / 3) * (ch + 1)
            for (j in 0 until ch) for (k in 0 until cw) {
                val sx = v[0] + k * v[2] / cw; val sy = v[1] + j * v[3] / ch
                val c = src[sy.coerceIn(0, H - 1) * W + sx.coerceIn(0, W - 1)]
                val lum = (C.r(c) * 3 + C.g(c) * 5 + C.b(c) * 2) / 10
                val f = if (j % 2 == 1) .8f else 1f
                fun m(q: Int) = ((lum + (q - lum) * .5f) * f).toInt()
                t.px[(y0 + j) * W + x0 + k] = C.rgb(m(C.r(c)), m(C.g(c)) + 6, m(C.b(c)))
            }
            if ((tempo * 1.5f).toInt() % 2 == 0) t.ponto(x0 + cw - 2, y0 + 1, 0xFFFF4040.toInt())
        }
    }
}
