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
        /** Onde termina, à direita, o pedaço da rua que aparece (coordenadas da rua). */
        const val BEIRADA = (W - SALA + RUA_X).toFloat()
        private val CADEIRA = 74f to 100f
        private val BOTAO_EM = 127f to 106f
        private val BOTAO_MESA = 94 to 66
        // interruptor da luz da guarita, na parede embaixo do botão do portão
        private const val INT_X = 141
        private const val INT_Y = 109
        private val INTERRUPTOR_EM = 127f to 119f
        // bebedouro: ele fica de frente para ele (a cabeça não passa por cima da TV nem da mesa)
        private val AGUA = 14f to 92f
        private val AGUA_VOLTA = 24f to 106f
        /**
         * O que ocupa o chão da sala (x0, y0, x1, y1): ninguém anda por dentro disso.
         * Bebedouro, mesa, armário, quadro de força, mesinha do café, caminha e pote do cachorro, sofá, planta, cadeira.
         */
        val MOVEIS = listOf(
            intArrayOf(5, 30, 22, 78), intArrayOf(20, 40, 129, 82), intArrayOf(129, 30, 145, 66), intArrayOf(140, 78, 149, 103),
            intArrayOf(59, 128, 84, 161), intArrayOf(10, 204, 44, 223), intArrayOf(47, 222, 59, 229), intArrayOf(90, 203, 140, 228),
            intArrayOf(0, 212, 21, 247), intArrayOf(64, 84, 85, 102),
        )
        // lugares de espera na calçada (coordenadas da rua)
        private val VAGAS_PE = listOf(100f to 140f, 248f to 138f, 122f to 154f, 268f to 154f, 96f to 162f, 240f to 160f)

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
    val rua = Rua(auto = false).also { it.dono = this }
    /** Avisa quando quem entrou chegou na porta do prédio. */
    var chegou: (String) -> Unit
        get() = rua.chegou
        set(v) { rua.chegou = v }
    private val r = Random(11)
    private var iniciado = false
    private var tempo = 0f
    private var botaoAceso = 0f
    // botãozinho do portão social, em cima da mesa: o controlador estica o braço sentado e aperta
    private var mesaAceso = 0f
    private var esticando = false
    private var braco = 0f

    // o controlador de acesso
    private val guarda = Ator("guarda", null, CADEIRA.first, CADEIRA.second).apply { pose = Pose.SENTADO; dir = 0; vel = 34f }
    private var passeio = 25f + r.nextFloat() * 30f
    private var tAperta = 0f
    /** Roupa, cabelo e acessórios do controlador (vem dos dados). */
    var visual: Avatar = Avatar.CONTROLADOR
    /** Todo mundo que entrou hoje já foi embora (vem dos dados). */
    var todosSairam = false
    /** Luz da guarita acesa? (1 acesa, 0 apagada; muda aos poucos) */
    var luzAcesa = true; private set
    private var luz = 1f
    private var esperaApagar = 0f
    val tempoCena get() = tempo
    /** Onde estão os pés do controlador (coordenadas da sala). */
    val guardaX get() = guarda.x
    val guardaY get() = guarda.y
    val guardaSentado get() = guarda.pose == Pose.SENTADO
    /** Retângulo da TV das câmeras na sala: x, y, largura, altura. */
    fun tv(): IntArray = pt("tv")

    private val info by lazy { Arte.json("cena/sala.json") }
    private fun pt(k: String): IntArray = info.optJSONArray(k)?.let { a -> IntArray(a.length()) { a.getInt(it) } } ?: IntArray(4)

    /**
     * Atualiza quem está lá fora e quem está dentro de carro (carros no pátio).
     * Na calçada só fica quem está a pé: quem tem carro ou moto está do outro lado, com o veículo,
     * e só aparece quando entra (vindo pela rua, da direita).
     */
    fun sync(fora: List<Esperando>, dentroDeCarro: List<Pair<String, String>>) {
        rua.syncVagas(dentroDeCarro)
        // portão vazio: ninguém fica esperando na calçada; a pessoa só aparece (vindo da direita) quando entra
        rua.atores.removeAll { it.papel == "espera" }
        iniciado = true
    }

    /**
     * ENTRAR: a pessoa vai até o portão e o controlador abre.
     * De carro ou moto: quem vai de carona sai andando para a direita (vai até o carro, fora da tela),
     * depois o veículo vem pela rua, da direita, já com eles dentro, e entra.
     */
    fun entra(id: String, av: Avatar, carro: String?, caronas: List<Pair<String, Avatar>> = emptyList()) {
        val ant = rua.ator(id)
        if (carro != null) {
            val vao = caronas.mapNotNull { rua.ator(it.first) }.filter { it.carro == null && it.papel == "espera" }
            for (c in vao) {
                c.fila.clear(); c.papel = "carona"; c.spot = -1; c.pose = Pose.EM_PE; c.vel = 40f
                c.roteiro(Vai(c.x + 6f, 150f), Vai(Rua.W + 34f, 150f), Faz { it.fim = true })
            }
            ant?.let { rua.atores.remove(it) }
            // aparece logo na beirada da tela e vem rápido
            val a = Ator(id, av, BEIRADA + 30f, Rua.FAIXA_ESQ).apply {
                this.carro = carro; dir = 1; papel = "entrando"; alpha = 0f   // aparece quando o lugar está livre
                if (Carros.moto(carro)) garupa = caronas.firstOrNull()?.second
            }
            if (vao.isNotEmpty()) a.roteiro(Ate { rua.atores.none { it.papel == "carona" && !it.fim } }, Pausa(1.2f))
            // espera a vez na rua (se tiver outro veículo manobrando ou gente atravessando) antes de virar para o portão
            a.roteiro(rua.esperaLugar(), Faz { it.alpha = 1f }, Faz { rua.som(Som.veiculo(carro) + "_chega") }, Vai(Rua.GX + 72f, Rua.FAIXA_ESQ, 80f), rua.esperaVez(),
                Vai(Rua.GX + 20f, Rua.FAIXA_ESQ, 60f), Vai(Rua.GX, 214f))
            rua.caronas[id] = caronas
            rua.roteiroEntraDeCarro(a)
            rua.atores.add(a)
        } else {
            val a = if (ant != null && ant.carro == null) ant else {
                ant?.let { rua.atores.remove(it) }
                Ator(id, av, BEIRADA + 10f, 150f).apply { rua.atores.add(this) }
            }
            a.papel = "entrando"; a.spot = -1; a.pose = Pose.EM_PE
            a.roteiro(Vai(Rua.GX + 40f, 146f, 70f))
            rua.roteiroEntraAPe(a)
        }
    }

    /** Saiu do prédio: passa pelo portão (o controlador abre) e vai embora. */
    fun sai(id: String, av: Avatar, carro: String?, garupa: Avatar? = null, caronas: List<Avatar> = emptyList(), esquerda: Boolean = false) {
        if (carro != null) rua.saiDeCarro(id, carro, esquerda, av, garupa, caronas = caronas) else rua.saiAPe(id, av, esquerda)
    }

    /** Lugar vago na calçada para quem volta a esperar (ou -1). */
    private fun lugarPe(): Int = -1   // ninguém fica esperando: quem volta vai embora pela direita

    /** Termina de voltar: fica esperando no lugar da calçada (ou some pela direita se não tem lugar ou não fica a pé). */
    private fun voltaPraCalcada(a: Ator, fica: Boolean) {
        val v = if (fica) lugarPe() else -1
        if (v < 0) { a.roteiro(Vai(Rua.GX + 30f, 152f), Vai(Rua.W + 34f, 152f), Faz { it.fim = true }); return }
        a.spot = v
        val (vx, vy) = VAGAS_PE[v]
        a.roteiro(Vai(vx, vy), Vira(0), Faz { it.papel = "espera"; it.timer = 3f })
    }

    /**
     * DESFAZER uma entrada: a pessoa volta para fora. Se já passou do portão, o portão abre de novo
     * (o controlador vai lá apertar o botão) e ela sai. De carro/moto, o veículo sai do pátio e vai
     * embora pela rua, para a direita; quem veio de carona desce lá e volta a pé para a calçada.
     * [fica] = a pessoa não tem veículo, então volta a esperar na calçada.
     */
    fun volta(id: String, av: Avatar, carro: String?, fica: Boolean, caronas: List<Pair<String, Avatar>> = emptyList()) {
        val a = rua.ator(id)
        // quem estava indo para o carro (carona) volta para a calçada
        val soltos = ArrayList<Pair<String, Avatar>>()
        for ((cid, cav) in caronas) {
            val c = rua.ator(cid)
            if (c != null && c.papel == "carona") { c.fila.clear(); c.papel = "voltando"; voltaPraCalcada(c, true) } else soltos.add(cid to cav)
        }
        fun desceCaronas() = Faz {
            for ((cid, cav) in soltos) {
                if (rua.ator(cid) != null) continue
                val n = Ator(cid, cav, Rua.W + 30f, 152f).apply { papel = "voltando"; vel = 30f }
                rua.atores.add(n); voltaPraCalcada(n, true)
            }
        }
        if (carro != null) {
            if (a != null && a.papel == "entrando") {
                // ainda estava chegando: dá meia-volta
                a.fila.clear(); rua.solta(id); a.papel = "saindo"; a.vel = 42f; a.alpha = 1f
                if (a.y < Rua.FY + 6f) a.roteiro(Vai(Rua.GX, 104f, 26f), Vira(2), Faz { rua.pede(it.id) }, Ate { rua.aberto }, Vai(Rua.GX, 150f, 30f), Faz { rua.solta(it.id) })
                a.roteiro(Faz { rua.som(Som.veiculo(carro) + "_sai") }, Vai(Rua.GX, Rua.FAIXA_DIR - 4f, 30f), Faz { rua.soltaPista(it.id) },
                    Vai(Rua.W + 60f, Rua.FAIXA_DIR, 60f), desceCaronas(), Faz { it.fim = true })
            } else {
                // quem desceu do carro e ia a pé para o prédio volta junto
                for ((cid, _) in caronas) rua.atores.removeAll { it.id == cid && it.papel == "andando" }
                rua.caronas.remove(id)
                rua.saiDeCarro(id, carro, false, av, if (Carros.moto(carro)) caronas.firstOrNull()?.second else null, depois = desceCaronas())
            }
            return
        }
        if (a != null && a.papel == "entrando") {
            a.fila.clear(); a.papel = "voltando"; a.pose = Pose.EM_PE; a.alpha = 1f
            if (a.y < Rua.FY + 6f) {
                if (a.y < 100f) a.roteiro(Vai(Rua.PORTA_X, 66f))
                a.roteiro(Vai(Rua.CRUZA_X, Rua.SOCIAL_DENTRO), *rua.pelaSocial(true))
            } else { rua.solta(id); rua.fechaSocial(id) }
            voltaPraCalcada(a, fica)
        } else {
            // já estava lá dentro: sai pela porta do prédio e passa pelo portão de novo
            rua.atores.removeAll { it.id == id }
            val n = Ator(id, av, Rua.PORTA_X, Rua.PORTA_Y + 2f).apply { alpha = 0f; dir = 2; vel = 32f; papel = "voltando" }
            n.roteiro(Fade(1f, 3f), Vai(Rua.PORTA_X, 66f), Vai(Rua.CRUZA_X, Rua.SOCIAL_DENTRO), *rua.pelaSocial(true))
            rua.atores.add(n)
            voltaPraCalcada(n, fica)
        }
    }

    override fun passo(dt: Float) {
        tempo += dt
        botaoAceso = (botaoAceso - dt).coerceAtLeast(0f)
        mesaAceso = (mesaAceso - dt).coerceAtLeast(0f)
        braco = if (esticando) minOf(1f, braco + dt * 4f) else maxOf(0f, braco - dt * 4f)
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
        controlador(dt)
        guarda.passo(dt)
    }

    /** Vai até o interruptor e aperta: a luz troca (acende ou apaga). */
    private fun roteiroLuz(acende: Boolean) = arrayOf(
        Vai(INTERRUPTOR_EM.first, INTERRUPTOR_EM.second), Vira(3), Faz { it.pose = Pose.APERTANDO; tAperta = 0f }, Pausa(.45f),
        Faz { luzAcesa = acende; Som.toca("interruptor", this@Guarita) }, Pausa(.3f), Faz { it.pose = Pose.EM_PE }, Pausa(.3f),
    )

    /**
     * De onde ele estiver andando, o primeiro passo para voltar ao meio da sala sem atravessar
     * os móveis (mesinha do café, caminha do cachorro, bebedouro, mesa).
     */
    private fun saiDoCanto(): Array<Passo> = when {
        guarda.y > 114f && guarda.x < 100f -> arrayOf<Passo>(Vai(40f, 120f))
        guarda.y < 102f && guarda.x < 40f -> arrayOf<Passo>(Vai(AGUA_VOLTA.first, AGUA_VOLTA.second))
        else -> arrayOf<Passo>()
    }

    private fun controlador(dt: Float) {
        if (guarda.pose == Pose.APERTANDO) tAperta += dt
        luz = if (luzAcesa) minOf(1f, luz + dt * 4f) else maxOf(0f, luz - dt * 4f)
        val pedindo = rua.querAbrir && !rua.liberado
        if (pedindo && guarda.dados != 1) {
            // larga o que estiver fazendo e vai apertar o botão (se a luz estava apagada, acende antes)
            guarda.fila.clear(); guarda.dados = 1
            if (guarda.pose == Pose.SENTADO) guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = CADEIRA.second + 6f }, Pausa(.3f))
            else saiDoCanto().let { c -> if (c.isNotEmpty()) guarda.roteiro(*c, Vai(74f, 110f)) }
            if (!luzAcesa) guarda.roteiro(*roteiroLuz(true))
            guarda.roteiro(
                Vai(BOTAO_EM.first, BOTAO_EM.second), Vira(3), Faz { it.pose = Pose.APERTANDO; tAperta = 0f }, Pausa(.5f),
                Faz { Som.toca("botao", this@Guarita); rua.abrir(); botaoAceso = 1.5f }, Pausa(.4f), Faz { it.pose = Pose.EM_PE; it.dados = 2 }, Pausa(.6f),
            )
            return
        }
        // alguém a pé no portão social: o controlador libera pelo botãozinho da mesa, sem levantar
        if (rua.querSocial && !rua.socialLiberado && !esticando && guarda.dados == 0) {
            val aperta = arrayOf(Faz { esticando = true }, Pausa(.35f),
                Faz { Som.toca("botao_mesa", this@Guarita); mesaAceso = 1.2f; rua.abrirSocial() }, Pausa(.3f), Faz { esticando = false }, Pausa(.25f))
            if (guarda.pose == Pose.SENTADO && guarda.livre) { guarda.roteiro(*aperta); return }
            if (guarda.pose != Pose.SENTADO) {
                // estava andando pela guarita: volta para a cadeira (acende a luz antes, se estiver apagada)
                guarda.fila.clear()
                guarda.roteiro(*saiDoCanto())
                if (!luzAcesa) guarda.roteiro(*roteiroLuz(true))
                guarda.roteiro(Vai(CADEIRA.first, CADEIRA.second + 6f), Vira(0), Faz { it.y = CADEIRA.second; it.pose = Pose.SENTADO; it.dir = 0 }, Pausa(.2f), *aperta)
                passeio = 30f + r.nextFloat() * 50f
                return
            }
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
        // a última pessoa do dia foi embora: uns 5 segundos depois ele levanta e apaga a luz
        val calmo = todosSairam && rua.atores.isEmpty() && !rua.querAbrir && rua.abertura <= 0f && !rua.querSocial
        if (luzAcesa && calmo) {
            esperaApagar += dt
            if (esperaApagar >= 5f) {
                esperaApagar = 0f
                guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = CADEIRA.second + 6f }, Pausa(.4f), *roteiroLuz(false),
                    Pausa(.4f), Vai(CADEIRA.first, CADEIRA.second + 6f), Vira(0), Faz { it.y = CADEIRA.second; it.pose = Pose.SENTADO; it.dir = 0 })
                passeio = 40f + r.nextFloat() * 60f
                return
            }
        } else esperaApagar = 0f
        // alguém entrou de novo (ou a luz foi apagada sem ninguém): sem pedido no portão, acende quando não está todo mundo fora
        if (!luzAcesa && !todosSairam) {
            guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = CADEIRA.second + 6f }, Pausa(.3f), *roteiroLuz(true),
                Vai(CADEIRA.first, CADEIRA.second + 6f), Vira(0), Faz { it.y = CADEIRA.second; it.pose = Pose.SENTADO; it.dir = 0 })
            return
        }
        if (!luzAcesa) return   // no escuro ele fica sentado vendo as câmeras
        passeio -= dt
        if (passeio > 0f) return
        passeio = 40f + r.nextFloat() * 60f
        val volta = arrayOf(Vai(CADEIRA.first, CADEIRA.second + 6f), Vira(0), Faz { it.y = CADEIRA.second; it.pose = Pose.SENTADO; it.dir = 0 })
        guarda.roteiro(Faz { it.pose = Pose.EM_PE; it.y = CADEIRA.second + 6f }, Pausa(.3f))
        when (r.nextInt(3)) {
            // água: fica na frente do bebedouro (longe da mesa e da TV)
            0 -> guarda.roteiro(Vai(AGUA_VOLTA.first, AGUA_VOLTA.second), Vai(AGUA.first, AGUA.second), Vira(0), Pausa(3.5f), Vai(AGUA_VOLTA.first, AGUA_VOLTA.second))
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
        // botãozinho do portão social na mesa
        val (mx, my) = BOTAO_MESA
        t.ret(mx - 2, my - 1, 5, 4, 0xFF2A2C33.toInt())
        t.ret(mx - 1, my - 1, 3, 2, if (mesaAceso > 0f) 0xFF7CFF8A.toInt() else 0xFFD84A3A.toInt())
        if (mesaAceso > 0f) t.ret(mx - 3, my - 3, 7, 7, 0xFF7CFF8A.toInt(), .3f)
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
        // interruptor da luz (tecla para cima = acesa)
        t.ret(INT_X, INT_Y, 6, 8, 0xFF2B2D35.toInt()); t.ret(INT_X + 1, INT_Y + 1, 4, 6, 0xFFF4F1EA.toInt())
        t.ret(INT_X + 2, if (luzAcesa) INT_Y + 2 else INT_Y + 4, 2, 2, 0xFF8A8E98.toInt())
        // zzz do cachorro
        val z = (tempo % 3f) / 3f
        t.ret(cao[0] - 10 + (z * 6).toInt(), cao[1] - 12 - (z * 10).toInt(), 3, 1, 0xFFFFFFFF.toInt(), 1f - z)
        t.ret(cao[0] - 9 + (z * 6).toInt(), cao[1] - 11 - (z * 10).toInt(), 1, 1, 0xFFFFFFFF.toInt(), 1f - z)
        t.ret(cao[0] - 10 + (z * 6).toInt(), cao[1] - 10 - (z * 10).toInt(), 3, 1, 0xFFFFFFFF.toInt(), 1f - z)
        t.semRecorte()
        if (luz < 1f) apaga(t, 1f - luz)
        cameras(t)
        if (luz < 1f) brilhoTela(t, 1f - luz)
    }

    /** Luz apagada: a sala fica no escuro (só a TV das câmeras e os leds continuam acesos). */
    private fun apaga(t: Tela, k: Float) {
        val f = 1f - .78f * k
        for (yy in 0 until H) for (xx in 0 until SALA) {
            val i = yy * W + xx; val c = t.px[i]
            t.px[i] = C.rgb((C.r(c) * f * (1 - .25f * k)).toInt(), (C.g(c) * f * (1 - .1f * k)).toInt(), (C.b(c) * f * (1 + .15f * k)).toInt().coerceAtMost(255))
        }
        // leds: botão do portão, telefone e o interruptor (que brilha um pouco no escuro)
        val b = pt("botao"); t.ret(b[0], b[1], 4, 4, 0xFF2E8A40.toInt(), k)
        t.ret(INT_X + 2, INT_Y + 4, 2, 2, 0xFF9AE0A0.toInt(), k * .8f)
    }

    /** O brilho azulado da TV das câmeras iluminando a mesa e o chão na frente. */
    private fun brilhoTela(t: Tela, k: Float) {
        val tv = pt("tv")
        val cx = tv[0] + tv[2] / 2; val cy = tv[1] + tv[3] + 14
        val rx = tv[2] / 2 + 14; val ry = 30
        for (j in -ry..ry) for (i in -rx..rx) {
            val d = (i * i).toFloat() / (rx * rx) + (j * j).toFloat() / (ry * ry)
            if (d < 1f) t.ponto(cx + i, cy + j, 0xFFA8C8FF.toInt(), k * (1f - d) * .35f)
        }
        // a borda da TV acesa
        t.ret(tv[0] - 1, tv[1] - 1, tv[2] + 2, 1, 0xFFA8C8FF.toInt(), k * .5f)
    }

    private fun desenhaGuarda(t: Tela) {
        val g = guarda
        val x = g.x.toInt(); val y = g.y.toInt()
        when (g.pose) {
            Pose.SENTADO -> {
                Boneco.desenha(t, visual, Anim.SENTA, g.dir, 2, x, y + 4, sombra = false)
                if (braco > 0f) bracoEsticado(t, x, y)
            }
            Pose.ANDANDO -> Boneco.desenha(t, visual, Anim.ANDA, g.dir, 1 + (g.andou / 3.6f).toInt() % 8, x, y)
            Pose.APERTANDO -> Boneco.desenha(t, visual, Anim.APERTA, g.dir, (tAperta * 12f).toInt().coerceIn(0, 6), x, y)
            Pose.EM_PE -> Boneco.desenha(t, visual, Anim.PARADO, g.dir, (tempo * 1.4f).toInt() % 2, x, y)
        }
    }

    /** Sentado de costas, estica o braço direito por cima da mesa até o botãozinho. */
    private fun bracoEsticado(t: Tela, x: Int, y: Int) {
        val ox = x + 7f; val oy = y - 15f                       // ombro direito
        val (mx, my) = BOTAO_MESA
        val hx = ox + (mx - ox) * braco; val hy = oy + (my + 1 - oy) * braco
        val manga = t.px.getOrNull((oy.toInt() + 2) * t.w + (x + 5)) ?: 0xFF3A4A6A.toInt()
        val pele = Avatar.PELES.getOrNull(visual.pele)?.second?.let { 0xFF000000.toInt() or it } ?: 0xFFD8A070.toInt()
        val passos = 14
        for (i in 0..passos) {
            val k = i / passos.toFloat()
            val px = (ox + (hx - ox) * k).toInt(); val py = (oy + (hy - oy) * k).toInt()
            t.ret(px - 1, py - 1, 4, 4, 0xFF1E1A1A.toInt())   // contorno
        }
        for (i in 0..passos) {
            val k = i / passos.toFloat()
            val px = (ox + (hx - ox) * k).toInt(); val py = (oy + (hy - oy) * k).toInt()
            t.ret(px, py, 2, 2, if (k < .4f) manga else pele)
        }
        t.ret(hx.toInt() - 1, hy.toInt() - 1, 3, 3, pele)        // mão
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
