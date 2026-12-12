package br.app.portaria.nativo.pixel

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Quem está esperando para entrar (com o veículo, se tiver). */
data class Fila(val id: String, val nome: String, val av: Avatar, val veiculo: String? = null, val cor: String = "prata")

/** Nome em cima da cabeça (a tela desenha por cima, com letra bonita). */
class Rotulo(val id: String, val nome: String, val cx: Float, val topo: Float, val veiculo: String?)

/** Os funcionários pequenininhos, no mesmo traço do controlador de acesso. */
object Mini {
    private val CORPO = listOf(
        "....kkkkk....",
        "..kkhhhhhkk..",
        ".khLLhhhhhhk.",
        ".khhhhhhhhhk.",
        ".khhshhhshhk.",
        ".khssssssshk.",
        ".kssesssessk.",
        ".kssssssssSk.",
        "..kSssmssSk..",
        "...kkSSSkk...",
        "..kccccccck..",
        ".kcckccckcck.",
        ".kcckccckCck.",
        ".ksktttttksk.",
        "..kkpppppkk..",
    )
    private val COSTAS = listOf(
        "....kkkkk....",
        "..kkhhhhhkk..",
        ".khLLhhhhhhk.",
        ".khhhhhhhhhk.",
        ".khhhhhhhhhk.",
        ".khhhhhhhhhk.",
        ".khhhhhhhhhk.",
        ".kHhhhhhhhHk.",
        "..kHhhhhhHk..",
        "...kkSSSkk...",
    )
    private val PES = listOf(
        listOf("...kppkpPk...", "...kbbkbbk...", "...kkkkkkk..."),
        listOf("...kppkpPk...", "..kbbkkbbk...", "..kkkk.kkk..."),
        listOf("...kppkpPk...", "...kbbkkbbk..", "...kkk.kkkk.."),
    )
    private val LADO = listOf(
        "...kkkkkk....",
        ".kkhhhhhhkk..",
        "khhLLhhhhhhk.",
        "khhhhhhhhhhk.",
        "kshhhhhhhhhk.",
        "ksssshhhhhhk.",
        "ksessshhhhhk.",
        "kssssssShhk..",
        ".kssmsSShk...",
        "..kkSSSkkk...",
        "...kccccck...",
        "...kcccCck...",
        "...kcccCck...",
        "...kcstCck...",
        "...kpppppk...",
    )
    private val PES_LADO = listOf(
        listOf("...kpppPk....", "..kbbbbbk....", "..kkkkkkk...."),
        listOf("..kppk.kPk...", ".kbbbk.kbbk..", ".kkkkk.kkkk.."),
        listOf("...kppkPk....", "..kbbbkbbk...", "..kkkkkkkk..."),
    )
    val PELE = listOf("#F1BD98", "#EDAA80", "#D9A070", "#C98A62", "#B5784F", "#A46A45", "#7A4A30")
    val CABELO = listOf("#1C1A18", "#3A2A20", "#5A3A24", "#8A5A34", "#C9A24A", "#9A4A22", "#8A8680", "#D8D4C8")
    val ROUPA = listOf(
        "#D8D0BC", "#2E2C2A", "#45464A", "#7A7A74", "#34405A", "#4A6A8A", "#7A9AB0", "#2F5A5A", "#4F6E4A",
        "#5A6040", "#8A3A30", "#5A2A2A", "#B06A30", "#B8963A", "#B07A80", "#6B5A7A", "#B8A888", "#6A4A30",
    )
    const val W = 15
    const val H = 19
    private val cache = HashMap<String, Img>()
    private val K = 0xFF0E0A06.toInt()

    private fun cor(l: List<String>, i: Int) = C.hex(l[Math.floorMod(i, l.size)])

    fun longo(a: Avatar) = a.fem && a.cabelo != "pixie"

    /** quadro: 0 parado, 1 e 2 andando. costas = andando para cima. lado = de perfil (olhando para a esquerda). */
    fun img(a: Avatar, quadro: Int, costas: Boolean, lado: Boolean = false): Img {
        val chave = "$a/$quadro/$costas/$lado"
        cache[chave]?.let { return it }
        val h = cor(CABELO, a.corCabelo); val c = cor(ROUPA, a.corCamisa); val p = cor(ROUPA, a.corCalca); val s = cor(PELE, a.pele)
        val sombra = 0xFF140F0A.toInt()
        val pal = mapOf(
            'k' to K, 'h' to h, 'H' to C.mix(h, sombra, .35f), 'L' to C.mix(h, 0xFFFFE6BE.toInt(), .3f),
            's' to s, 'S' to C.mix(s, 0xFF783228.toInt(), .28f), 'e' to 0xFF140E0A.toInt(), 'm' to C.mix(s, 0xFF78281E.toInt(), .45f),
            'c' to c, 'C' to C.mix(c, sombra, .3f), 't' to C.mix(p, sombra, .4f), 'p' to p, 'P' to C.mix(p, sombra, .3f),
            'b' to 0xFF3A3228.toInt(),
        )
        val linhas = when {
            lado -> LADO + PES_LADO[quadro]
            costas -> COSTAS + CORPO.drop(COSTAS.size) + PES[quadro]
            else -> CORPO + PES[quadro]
        }
        val im = Img(W, H)
        if (longo(a)) {
            val xs = if (lado) 7..12 else 2..12
            for (y in 3..11) for (x in xs) im.px[y * W + x] = h
            contorna(im)
        }
        for ((y, r) in linhas.withIndex()) for ((x, ch) in r.withIndex()) {
            if (ch == '.') continue
            im.px[y * W + x + 1] = pal[ch] ?: K
        }
        cache[chave] = im
        return im
    }

    fun contorna(im: Img) {
        val o = im.px.copyOf()
        for (y in 0 until im.h) for (x in 0 until im.w) {
            if (o[y * im.w + x] ushr 24 != 0) continue
            var viz = false
            if (x > 0 && o[y * im.w + x - 1] ushr 24 != 0) viz = true
            if (x < im.w - 1 && o[y * im.w + x + 1] ushr 24 != 0) viz = true
            if (y > 0 && o[(y - 1) * im.w + x] ushr 24 != 0) viz = true
            if (y < im.h - 1 && o[(y + 1) * im.w + x] ushr 24 != 0) viz = true
            if (viz) im.px[y * im.w + x] = K
        }
    }
}

/**
 * A tela principal: o controlador de acesso atrás da cancela (em cima) e
 * os funcionários esperando para entrar (embaixo). Tem as cenas de entrada
 * a pé e de carro/moto (com carona).
 */
class Portao(private val semente: Int = 7, val saida: Boolean = false) : Palco {
    override val w = W
    override var h = 190
        private set

    companion object {
        const val W = 97
        const val CURVA = 88          // meio-fio (começo da parte de fora)
        const val CASA_X = 36f; const val CASA_Y = 72f     // onde o guarda fica
        const val PAINEL_X = 45f; const val PAINEL_Y = 70f
        const val LONGE_X = 17f; const val LONGE_Y = 73f   // para onde ele se afasta
        const val VAO_X = 47f                               // por onde se passa
        const val ESPERA_Y = 84f
        const val PIVO_X = 85; const val PIVO_Y = 62
    }

    private val rnd = Random(semente)
    val guarda = Ator("guarda", null, CASA_X, CASA_Y).apply { dir = 3; vel = 26f }
    val gente = LinkedHashMap<String, Ator>()
    private val dados = HashMap<String, Fila>()
    private val reservados = HashSet<String>()
    private var ordem = listOf<String>()
    var veiculo: Ator? = null
        private set
    private var veiculoTipo = "carro"
    private var motorista: Avatar? = null

    var cancela = 0f            // 0 fechada, 1 aberta
        private set
    private var cancelaAlvo = 0f
    private var luzVerde = 0f
    private var luzVermelha = 0f
    private var t = 0f

    // ---- roteiro das cutscenes ----
    private class Etapa(val comeca: () -> Unit, val acabou: () -> Boolean) { var foi = false }
    private val etapas = ArrayDeque<Etapa>()
    private val cortes = ArrayDeque<() -> Unit>()
    val ocupado get() = etapas.isNotEmpty() || cortes.isNotEmpty()

    private fun etapa(comeca: () -> Unit = {}, acabou: () -> Boolean) { etapas.addLast(Etapa(comeca, acabou)) }
    private fun espera(s: Float) { var r = s; etapa({ r = s }) { r -= ultimoDt; r <= 0f } }
    private var ultimoDt = 0f

    override fun ajusta(novoH: Int) {
        val n = max(150, novoH)
        if (n != h) { h = n; reposiciona(false) }
    }

    // ---- quem está esperando ----
    fun sync(lista: List<Fila>) {
        val primeira = gente.isEmpty() && ordem.isEmpty()
        val ids = lista.map { it.id }.toSet()
        for (f in lista) {
            dados[f.id] = f
            val a = gente[f.id]
            if (a == null) {
                val lado = if (rnd.nextBoolean()) -12f else W + 12f
                gente[f.id] = Ator(f.id, f.av, lado, CURVA + 30f + rnd.nextInt(40)).apply { vel = 22f; dados = if (primeira) 0 else 1 }
            } else a.av = f.av
        }
        for (id in gente.keys.toList()) if (id !in ids && id !in reservados) { gente.remove(id); dados.remove(id) }
        val nova = lista.map { it.id }
        if (nova != ordem) { ordem = nova; reposiciona(!primeira) }
    }

    /** Onde cada um fica (fileiras intercaladas, sem ficar colado). */
    fun vaga(i: Int, n: Int): Pair<Float, Float> {
        val y0 = CURVA + 28f
        val baixo = h - 4f
        var cols = 5; var rows = 1; var passoY = 0f
        while (true) {
            rows = max(1, ceil(n / cols.toFloat()).toInt())
            passoY = if (rows > 1) min(26f, (baixo - y0) / (rows - 1)) else 0f
            if (rows == 1 || passoY >= 17f || cols >= 8) break
            cols++
        }
        val r = i / cols; val c = i % cols
        val passoX = (W - 4f - Mini.W) / (cols - 1 + .35f)
        val x = 2f + c * passoX + (if (r % 2 == 1) passoX * .35f else 0f) + Mini.W / 2f
        return x to (y0 + r * passoY)
    }

    private fun reposiciona(andando: Boolean) {
        val lista = ordem.filter { it in gente && it !in reservados }
        for ((i, id) in lista.withIndex()) {
            val a = gente[id] ?: continue
            val (x, y) = vaga(i, lista.size)
            a.fila.clear()
            if (andando || a.dados == 1) a.roteiro(Vai(x, y)) else { a.x = x; a.y = y }
            a.roteiro(Faz { it.dados = 0; it.dir = 2 })
        }
    }

    private fun voltaTodos() {
        val lista = ordem.filter { it in gente && it !in reservados }
        for ((i, id) in lista.withIndex()) {
            val a = gente[id] ?: continue
            val (x, y) = vaga(i, lista.size)
            a.fila.clear(); a.roteiro(Fade(1f, 4f), Vai(x, y), Faz { it.dir = 2 })
        }
    }

    // ---- guarda ----
    private fun guardaVaiAoPainel(verde: Boolean = true) { guarda.roteiro(Vai(PAINEL_X, if (verde) PAINEL_Y else PAINEL_Y + 5f), Vira(3)) }
    private fun aperta(verde: Boolean) {
        // põe a arma para trás, aperta com a mão e pega a arma de novo
        etapa({ guarda.dados = 1 }) { true }
        espera(.35f)
        etapa({ guarda.pose = Pose.APERTANDO; if (verde) { luzVerde = 1f; cancelaAlvo = 1f } else { luzVermelha = 1f; cancelaAlvo = 0f } }) { true }
        espera(.5f)
        etapa({ guarda.pose = Pose.EM_PE }) { true }
        espera(.35f)
        etapa({ guarda.dados = 0 }) { true }
    }

    // ---- cutscene: entrada a pé ----
    // quem está passando pela cancela aberta (várias pessoas seguidas)
    private var sessaoAPe = false
    private val passando = HashSet<String>()
    private var ultimaPassagem = 0f
    private var nPassagem = 0
    private val pendentes = mutableListOf<String>()

    /** A pessoa vai até a cancela, espera abrir e entra. */
    private fun passa(id: String) {
        val p = gente[id] ?: run { reservados -= id; return }
        passando += id
        val k = nPassagem++ % 3
        p.fila.clear()
        p.roteiro(
            Vai(VAO_X - 3f + k * 3f, ESPERA_Y + k * 2f), Vira(0),
            Ate { cancela >= .98f },
            *(if (saida) arrayOf(Vai(VAO_X, 56f), Vai(VAO_X, 49f), Vai(if (rnd.nextBoolean()) -14f else W + 14f, 49f), Fade(0f, 6f))
              else arrayOf(Vai(VAO_X, 66f), Vai(VAO_X + 2f, 54f), Fade(0f, 3f))),
            Faz { gente.remove(id); reservados -= id; passando -= id; ultimaPassagem = this.t },
        )
    }

    /**
     * Entrada a pé. Se a cancela já está aberta (ou abrindo) para outra pessoa,
     * a pessoa só entra junto; a cancela só fecha quando ninguém mais estiver passando.
     */
    fun entraAPe(id: String) {
        reservados += id
        if (sessaoAPe) { passa(id); return }
        pendentes += id
        if (pendentes.size > 1) return
        cortes.addLast {
            sessaoAPe = true
            val l = pendentes.toList(); pendentes.clear()
            l.forEach { passa(it) }
            etapa({ guardaVaiAoPainel() }) { guarda.livre }
            aperta(true)
            etapa({ guarda.roteiro(Vai(LONGE_X, LONGE_Y), Vira(3)) }) { cancela >= .98f && guarda.livre }
            // espera todo mundo passar (e mais um pouquinho, caso alguém novo seja tocado)
            etapa({ ultimaPassagem = this.t }) {
                val acabou = passando.isEmpty() && this.t - ultimaPassagem > 1.6f
                if (acabou) sessaoAPe = false
                acabou
            }
            etapa({ guardaVaiAoPainel(false) }) { guarda.livre }
            aperta(false)
            etapa({ guarda.roteiro(Vai(CASA_X, CASA_Y), Vira(3)); reposiciona(true) }) { cancela <= .02f && guarda.livre }
        }
    }

    // ---- cutscene: entrada de carro ou moto, com carona ----
    fun entraDeVeiculo(id: String, tipo: String, cor: String, caronas: List<String>) {
        val todos = listOf(id) + caronas
        reservados += todos
        cortes.addLast {
            val vao = todos.mapNotNull { gente[it] }
            if (vao.isEmpty()) { reservados -= todos.toSet(); return@addLast }
            val resto = gente.filterKeys { it !in todos && it !in reservados }.values.toList()
            etapa({
                // quem vai no veículo sai pela direita; o resto sai da tela
                for (a in vao) { a.fila.clear(); a.roteiro(Vai(W + 12f, a.y, 30f), Fade(0f, 6f)) }
                for (a in resto) { a.fila.clear(); val lado = if (a.x < W / 2f) -14f else W + 14f; a.roteiro(Vai(lado, a.y, 34f), Fade(0f, 6f)) }
                guardaVaiAoPainel()
            }) { vao.all { it.livre } && resto.all { it.livre } && guarda.livre }
            aperta(true)
            etapa({
                guarda.roteiro(Vai(LONGE_X, LONGE_Y), Vira(3))
                veiculoTipo = tipo; motorista = dados[id]?.av
                veiculo = Ator("veiculo", null, W + 30f, CURVA + 22f).apply {
                    carro = cor; dir = 1
                    if (saida) roteiro(Vai(VAO_X, CURVA + 22f, 34f), Pausa(.35f), Vira(0), Vai(VAO_X, 42f, 22f), Pausa(.2f), Vai(W + 40f, 40f, 40f), Fade(0f, 6f))
                    else roteiro(Vai(VAO_X, CURVA + 22f, 34f), Pausa(.35f), Vira(0), Vai(VAO_X, 66f, 22f), Vai(VAO_X, 50f, 18f), Fade(0f, 3f))
                }
            }) { cancela >= .98f && (veiculo?.alpha ?: 0f) <= .01f }
            etapa({
                veiculo = null
                for (i in todos) gente.remove(i)
                reservados -= todos.toSet()
                guardaVaiAoPainel(false)
            }) { guarda.livre }
            aperta(false)
            etapa({ guarda.roteiro(Vai(CASA_X, CASA_Y), Vira(3)); voltaTodos() }) {
                cancela <= .02f && guarda.livre && gente.values.all { it.livre }
            }
        }
    }

    override fun passo(dt: Float) {
        t += dt; ultimoDt = dt
        if (etapas.isEmpty() && cortes.isNotEmpty()) cortes.removeFirst().invoke()
        var n = 0
        while (etapas.isNotEmpty() && n++ < 6) {
            val e = etapas.first()
            if (!e.foi) { e.foi = true; e.comeca() }
            if (e.acabou()) etapas.removeFirst() else break
        }
        guarda.passo(dt)
        for (a in gente.values.toList()) {
            a.passo(dt)
            // parados: às vezes olham para o lado
            if (a.livre && a.id !in reservados && !ocupado && rnd.nextFloat() < dt * .08f) a.dir = listOf(1, 2, 2, 3)[rnd.nextInt(4)]
        }
        veiculo?.passo(dt)
        val vc = .9f * dt
        cancela = if (cancela < cancelaAlvo) min(cancelaAlvo, cancela + vc) else max(cancelaAlvo, cancela - vc)
        luzVerde = max(0f, luzVerde - dt * .7f); luzVermelha = max(0f, luzVermelha - dt * .7f)
    }

    override fun rotulos(): List<Rotulo> = gente.values.filter { it.alpha > .6f && it.x > -6 && it.x < W + 6 }.map { a ->
        val f = dados[a.id]
        Rotulo(a.id, f?.nome ?: "", a.x, a.y - Mini.H, f?.veiculo)
    }

    /** Quem foi tocado (coordenadas da cena). */
    override fun quem(x: Float, y: Float): String? {
        return gente.values.filter { it.alpha > .6f && it.id !in reservados }.sortedByDescending { it.y }.firstOrNull { a ->
            x >= a.x - 8f && x <= a.x + 8f && y >= a.y - Mini.H - 7f && y <= a.y + 2f
        }?.id
    }

    // ---- desenho ----
    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        Arte.img(if (saida) "portao/saida_fundo.png" else "portao/fundo.png")?.let { t.img(it, 0, 0) }
        val chao = Arte.img("portao/chao.png")
        if (chao != null) {
            var y = 87; var vira = false
            while (y < h) {
                for (j in 0 until chao.h) {
                    val yy = y + j; if (yy >= h) break
                    val sj = if (vira) chao.h - 1 - j else j
                    for (i in 0 until min(W, chao.w)) t.px[yy * t.w + i] = chao.px[sj * chao.w + i] or (0xFF shl 24)
                }
                y += chao.h; vira = !vira
            }
        }
        val k = 0xFF0E0A06.toInt()
        t.ret(0, CURVA, W, 2, k); t.ret(0, CURVA + 2, W, 2, 0xFF968C76.toInt()); t.ret(0, CURVA + 4, W, 1, 0xFF3C362C.toInt())
        if (saida) {
            // pátio de dentro: vagas pintadas de amarelo
            val am = 0xFFB8963A.toInt()
            for (x in 4 until W step 19) t.ret(x, CURVA + 6, 1, 14, am)
            for (x in 0 until W step 6) t.ret(x, h - 3, 3, 1, am)
        }

        val itens = mutableListOf<Item>()
        // painel dos botões
        itens += Item(66f) { painel(t) }
        itens += Item(guarda.y) { desenhaGuarda(t) }
        itens += Item(if (saida) 60f else 76f) { if (saida) grade(t) else cancela(t) }
        for (a in gente.values) itens += Item(a.y) { pessoa(t, a) }
        veiculo?.let { v -> itens += Item(v.y) { desenhaVeiculo(t, v) } }
        desenhaOrdenado(itens)
        t.noite(0, 0, W, h, noiteDe(minuto) * .8f)
    }

    private fun painel(t: Tela) {
        val k = 0xFF0E0A06.toInt(); val ca = 0xFF48494B.toInt()
        t.ret(59, 58, 3, 17, k); t.ret(60, 59, 1, 15, ca)
        t.ret(56, 46, 10, 14, k); t.ret(57, 47, 8, 12, ca); t.ret(57, 47, 8, 1, 0xFF787876.toInt())
        val verde = C.mix(0xFF469646.toInt(), 0xFFB4F0A0.toInt(), luzVerde)
        val verm = C.mix(0xFFB43C32.toInt(), 0xFFFFB0A0.toInt(), luzVermelha)
        t.ret(58, 48, 5, 5, k); t.ret(59, 49, 3, 3, verde); t.ponto(59, 49, 0xFFB4E6AA.toInt())
        t.ret(58, 53, 5, 5, k); t.ret(59, 54, 3, 3, verm); t.ponto(59, 54, 0xFFF0AA96.toInt())
        t.ret(63, 49, 1, 3, 0xFF1E1E1C.toInt()); t.ret(63, 54, 1, 3, 0xFF1E1E1C.toInt())
        if (luzVerde > .05f) t.luz(60, 50, 4, 4, luzVerde)
        if (luzVermelha > .05f) t.luz(60, 55, 4, 4, luzVermelha)
        t.sombra(60, 75, 3, 1, .3f)
    }

    private fun desenhaGuarda(t: Tela) {
        val g = guarda
        val nome = when {
            g.pose == Pose.APERTANDO -> "portao/guarda_aperta.png"
            g.pose == Pose.ANDANDO -> if (((g.andou / 4f).toInt() % 2) == 0) "portao/guarda_a1.png" else "portao/guarda_a2.png"
            g.dados == 1 -> "portao/guarda_arma_atras.png"
            else -> "portao/guarda.png"
        }
        val im = Arte.img(nome) ?: return
        val flip = g.dir == 1
        val bob = if (g.pose == Pose.EM_PE && ((this.t * 1.2f).toInt() % 2 == 1)) 1 else 0
        val ap = 0
        t.sombra(g.x.toInt(), g.y.toInt(), 8, 2, .3f)
        t.img(im, g.x.toInt() - im.w / 2 + (if (flip) ap else -ap), g.y.toInt() - im.h + 1, flip = flip)
        if (bob == 1) {
            // respirando: a parte de cima sobe 1 pixel
            val x0 = g.x.toInt() - im.w / 2; val y0 = g.y.toInt() - im.h + 1
            t.img(im, x0, y0 - 1, 0, 0, im.w, 21, flip = flip)
        }
    }

    private fun cancela(t: Tela) {
        val k = 0xFF0E0A06.toInt()
        val ang = cancela * 1.45f
        val cx = -cos(ang); val cy = -sin(ang)
        val len = 82
        // contorno
        var s = 0f
        while (s <= len) {
            val x = PIVO_X + cx * s; val y = PIVO_Y + cy * s
            t.ret(x.toInt() - 2, y.toInt() - 2, 5, 5, k)
            s += .5f
        }
        s = 0f
        while (s <= len - 1) {
            val x = PIVO_X + cx * s; val y = PIVO_Y + cy * s
            val c = when {
                s > len - 3 -> 0xFFC83228.toInt()
                ((s / 6f).toInt() % 2) == 0 -> 0xFFE1D7BE.toInt()
                else -> 0xFFC98A2C.toInt()
            }
            t.ret(x.toInt() - 1, y.toInt() - 1, 3, 3, c)
            t.ponto((x - cy).toInt(), (y + cx).toInt() - 1, C.mix(c, 0xFFFFF0D0.toInt(), .3f))
            s += .5f
        }
        Arte.img("portao/caixa.png")?.let { t.sombra(86, 83, 8, 2, .35f); t.img(it, 79, 53) }
    }

    /** Portão de grade que desliza para a direita (saída). */
    private fun grade(t: Tela) {
        val k = 0xFF0E0A06.toInt(); val m = 0xFF3C4A3A.toInt(); val l = 0xFF66765E.toInt()
        val abre = (cancela * 78f).toInt()
        t.sombra(44, 67, 40, 1, .25f)
        t.recorta(4, 0, 82, h)
        val x0 = 4 + abre; val x1 = 81 + abre
        t.ret(x0 - 1, 48, x1 - x0 + 3, 3, k); t.ret(x0, 49, x1 - x0 + 1, 1, l)
        t.ret(x0 - 1, 63, x1 - x0 + 3, 3, k); t.ret(x0, 64, x1 - x0 + 1, 1, m)
        var x = x0
        while (x <= x1) {
            t.ret(x - 1, 46, 3, 18, k); t.ret(x, 47, 1, 16, m); t.ponto(x, 47, l)
            x += 4
        }
        t.ret(x0 + 30, 54, 16, 5, k); t.ret(x0 + 31, 55, 14, 3, 0xFFE1D7BE.toInt()); t.ret(x0 + 33, 56, 10, 1, 0xFFC98A2C.toInt())
        t.semRecorte()
        // pilar da esquerda
        t.ret(0, 42, 5, 26, k); t.ret(1, 43, 3, 24, 0xFF948B72.toInt()); t.ret(1, 43, 3, 1, 0xFFB0A68C.toInt())
        Arte.img("portao/caixa.png")?.let { t.sombra(86, 83, 8, 2, .35f); t.img(it, 79, 53) }
    }

    private fun pessoa(t: Tela, a: Ator) {
        val av = a.av ?: return
        if (a.alpha <= .01f) return
        val andando = a.pose == Pose.ANDANDO
        val q = if (andando) 1 + ((a.andou / 2.2f).toInt() % 2) else 0
        val costas = a.dir == 0
        val lado = a.dir == 1 || a.dir == 3
        val im = Mini.img(av, q, costas, lado)
        t.sombra(a.x.toInt(), a.y.toInt(), 5, 1, .3f * a.alpha)
        val bob = if (andando && q == 1) 1 else 0
        t.img(im, a.x.toInt() - Mini.W / 2, a.y.toInt() - Mini.H + 1 - bob, flip = a.dir == 3, alpha = a.alpha)
    }

    private fun desenhaVeiculo(t: Tela, v: Ator) {
        val cor = v.carro ?: "prata"
        val lado = v.dir == 1 || v.dir == 3
        val nome = "portao/${veiculoTipo}_${cor}_${if (lado) "lado" else "costas"}.png"
        val im = Arte.img(nome) ?: return
        val x = v.x.toInt(); val y = v.y.toInt()
        t.sombra(x, y, im.w / 2 - 2, 2, .3f * v.alpha)
        if (veiculoTipo == "moto") {
            // quem pilota aparece em cima da moto
            val m = motorista
            if (m != null) {
                val p = Mini.img(m, 0, !lado, lado)
                t.img(p, x - Mini.W / 2 + (if (v.dir == 3) 1 else 0), y - im.h - 11, 0, 0, p.w, 14, flip = v.dir == 3, alpha = v.alpha)
            }
        }
        // o carro está desenhado olhando para a esquerda; a moto, para a direita
        val flip = if (veiculoTipo == "moto") v.dir == 1 else v.dir == 3
        t.img(im, x - im.w / 2, y - im.h + 1, flip = flip, alpha = v.alpha)
    }
}
