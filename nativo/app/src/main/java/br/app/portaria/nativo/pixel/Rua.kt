package br.app.portaria.nativo.pixel

import org.json.JSONArray

/**
 * O lado de fora da empresa: prédio, pátio com vagas, muro com grade, portão de correr,
 * calçada e rua. Usado na tela inicial (um pedaço) e na tela de saída (inteiro).
 *
 * auto = o portão abre sozinho quando alguém pede (na tela de saída não aparece o controlador).
 */
class Rua(private val auto: Boolean) {
    companion object {
        const val W = 360
        const val H = 252
        const val FY = 120f          // linha do muro/portão
        const val GX = 180f          // meio do portão
        const val G0 = 136
        const val G1 = 224
        const val PORTA_X = 157f
        const val PORTA_Y = 52f
        const val VAGA_Y = 88f
        const val FAIXA_DIR = 238f   // faixa da rua de quem vai para a direita
        const val FAIXA_ESQ = 206f
        val VAGAS = listOf(19, 49, 79, 109, 259, 289, 319, 349)
        // portãozinho social (de quem vai a pé), à esquerda do portão dos carros
        const val S0 = 93
        const val S1 = 117
        const val SX = 105f
    }

    val atores = ArrayList<Ator>()
    /** Avisa quando alguém que entrou chegou na porta do prédio (aí aparece lá dentro). */
    var chegou: (String) -> Unit = {}
    /** A cena dona desta rua (o som só toca se ela estiver na tela). */
    var dono: Any? = null
    private var tempoPorta = -9f
    private var movendo = 0      // portão: 1 abrindo, -1 fechando
    fun som(nome: String) { Som.toca(nome, dono) }
    /** Porta do prédio (várias pessoas juntas fazem um barulho só). */
    private fun somPorta() { if (tempo - tempoPorta > 1.6f) { tempoPorta = tempo; som("porta") } }
    /** Quem veio junto em cada carro/moto: desce depois que estaciona e vai até a porta. */
    val caronas = HashMap<String, List<Pair<String, Avatar>>>()
    private val querem = LinkedHashSet<String>()
    var liberado = false; private set
    var abertura = 0f; private set
    private var fechaEm = 0f
    private var autoT = 0f
    private var tempo = 0f
    /** vaga -> (id, cor) dos carros estacionados no pátio */
    val vagas = arrayOfNulls<Pair<String, String>>(VAGAS.size)
    private val reservadas = HashSet<Int>()
    private val reservaPor = HashMap<String, Int>()
    /** A vaga do veículo: onde está estacionado ou para onde está indo. */
    fun vagaPlanejada(id: String) = vagaDe(id).takeIf { it >= 0 } ?: reservaPor[id] ?: -1

    private val info by lazy { Arte.json("cena/fora.json") }
    private val janelas: List<IntArray> by lazy { lista(info.optJSONArray("janelas")) }
    private val postes: List<IntArray> by lazy { lista(info.optJSONArray("postes")) }
    private val luzes: List<IntArray> by lazy { lista(info.optJSONArray("luzes")) }

    private fun lista(a: JSONArray?): List<IntArray> =
        if (a == null) emptyList() else (0 until a.length()).map { i -> val r = a.getJSONArray(i); IntArray(r.length()) { r.getInt(it) } }

    val querAbrir get() = querem.isNotEmpty()
    val aberto get() = abertura >= .98f

    // ---------- portão social ----------
    private val queremSocial = LinkedHashSet<String>()
    /** A trava do portão social foi liberada (o controlador apertou o botãozinho da mesa). */
    var socialLiberado = false; private set
    /** 0 fechado, 1 aberto. */
    var social = 0f; private set
    private var empurrando = false
    private var socialT = 0f
    val querSocial get() = queremSocial.isNotEmpty()
    fun pedeSocial(id: String) { queremSocial.add(id) }
    /** O controlador apertou o botãozinho da mesa: a trava solta (zumbido). */
    fun abrirSocial() { if (queremSocial.isNotEmpty() && !socialLiberado) { socialLiberado = true; som("trava") } }
    /** A pessoa empurra o portão. */
    private fun empurra() { if (!empurrando && social <= .05f) som("social_abre"); empurrando = true }
    /** Passou: a própria pessoa fecha o portão (se ninguém mais estiver esperando). */
    fun fechaSocial(id: String) {
        queremSocial.remove(id)
        if (queremSocial.isEmpty()) { empurrando = false; socialLiberado = false }
    }
    /** Os passos para atravessar o portão social (de fora para dentro ou de dentro para fora). */
    fun pelaSocial(saindo: Boolean): Array<Passo> {
        val antes = if (saindo) 106f else 136f
        val depois = if (saindo) 134f else 108f
        return arrayOf(
            Vai(SX, antes), Vira(if (saindo) 2 else 0), Faz { pedeSocial(it.id) }, Ate { socialLiberado },
            Pausa(.2f), Faz { empurra() }, Ate { social > .85f }, Vai(SX, depois, 26f),
            Vira(if (saindo) 0 else 2), Pausa(.3f), Faz { fechaSocial(it.id) }, Pausa(.35f),
        )
    }

    fun pede(id: String) { querem.add(id) }
    fun solta(id: String) { querem.remove(id) }
    /** O controlador apertou o botão. */
    fun abrir() { if (querem.isNotEmpty()) liberado = true }

    fun ator(id: String) = atores.firstOrNull { it.id == id && !it.fim }

    // ---------- estacionamento ----------
    fun vagaDe(id: String) = vagas.indexOfFirst { it?.first == id }
    fun vagaLivre(id: String): Int {
        vagaDe(id).let { if (it >= 0) return it }
        val ordem = listOf(3, 4, 2, 5, 1, 6, 0, 7)
        return ordem.firstOrNull { vagas[it] == null && it !in reservadas } ?: -1
    }
    fun estaciona(v: Int, id: String, cor: String) { if (v in vagas.indices) vagas[v] = id to cor }
    fun desocupa(id: String) { for (i in vagas.indices) if (vagas[i]?.first == id) vagas[i] = null }

    /** Quem está dentro de carro: os carros ficam no pátio (sem contar quem está se mexendo agora). */
    fun syncVagas(dentroDeCarro: List<Pair<String, String>>, modelo: Rua? = null) {
        val ids = dentroDeCarro.map { it.first }.toSet()
        for (i in vagas.indices) { val v = vagas[i]; if (v != null && v.first !in ids && ator(v.first) == null) vagas[i] = null }
        for ((id, cor) in dentroDeCarro) {
            if (ator(id) != null) continue
            // na mesma vaga da outra tela (a tela inicial), para as duas mostrarem igual
            // ainda chegando na outra tela: só aparece aqui quando estacionar lá
            if (modelo != null && modelo.vagaDe(id) < 0 && modelo.ator(id) != null) continue
            val m = modelo?.vagaDe(id) ?: -1
            val atual = vagaDe(id)
            if (m >= 0 && atual != m && vagas[m] == null) { if (atual >= 0) vagas[atual] = null; vagas[m] = id to cor; continue }
            if (atual >= 0) continue
            val v = vagaLivre(id); if (v >= 0) vagas[v] = id to cor
        }
    }

    fun passo(dt: Float) {
        tempo += dt
        val antes = abertura
        for (a in atores.toList()) a.passo(dt)   // cópia: um passo pode pôr gente nova na cena
        atores.removeAll { it.fim }
        querem.retainAll(atores.map { it.id }.toSet())
        if (auto && querem.isNotEmpty()) { autoT += dt; if (autoT > .5f) liberado = true } else autoT = 0f
        if (querem.isEmpty()) liberado = false
        // portão social: na tela de saída a trava solta sozinha
        queremSocial.retainAll(atores.map { it.id }.toSet())
        if (queremSocial.isEmpty()) { socialLiberado = false; empurrando = false }
        if (auto && queremSocial.isNotEmpty() && !socialLiberado) { socialT += dt; if (socialT > .5f) { socialT = 0f; abrirSocial() } } else socialT = 0f
        val sAntes = social
        social = if (empurrando) (social + dt * 2.2f).coerceAtMost(1f) else (social - dt * 2.6f).coerceAtLeast(0f)
        if (sAntes > 0f && social == 0f) som("social_fecha")
        if (liberado && querem.isNotEmpty()) { abertura = (abertura + dt * .6f).coerceAtMost(1f); fechaEm = 1.4f }
        else { fechaEm -= dt; if (fechaEm <= 0f) abertura = (abertura - dt * .45f).coerceAtLeast(0f) }
        // barulho do motor do portão quando começa a abrir ou a fechar
        val m = if (abertura > antes) 1 else if (abertura < antes) -1 else 0
        if (m != 0 && m != movendo) som(if (m > 0) "portao_abre" else "portao_fecha")
        movendo = m
    }

    /**
     * Desenha com o canto do mundo em (dx, 0). Só dentro de [cx0, cx1) da tela.
     */
    fun desenha(t: Tela, dx: Int, cx0: Int, cx1: Int, minuto: Int, extra: MutableList<Item> = ArrayList()) {
        t.recorta(cx0, 0, cx1, H)
        Arte.img("cena/fora.png")?.let { t.img(it, dx, 0) }
        val l = extra
        for ((i, v) in vagas.withIndex()) if (v != null) {
            val vx = VAGAS[i]; l.add(Item(VAGA_Y) { Carros.desenha(t, v.second, 0, vx + dx, VAGA_Y.toInt()) })
        }
        for (a in atores) l.add(Item(a.y) { a.desenha(t, dx) })
        Arte.img("cena/grade.png")?.let { g -> l.add(Item(FY) { t.img(g, dx, FY.toInt() - 40) }) }
        l.add(Item(FY + .4f) { desenhaSocial(t, dx) })
        Arte.img("cena/portao.png")?.let { p ->
            val ox = (abertura * (G1 - G0 - 6)).toInt()
            l.add(Item(FY + .5f) { t.img(p, dx + G0 - 1 + ox, FY.toInt() - 36) })
        }
        Arte.img("cena/poste.png")?.let { p -> for (q in postes) l.add(Item(q[1].toFloat()) { t.img(p, dx + q[0] - 7, q[1] - 63) }) }
        desenhaOrdenado(l)
        // luz do céu conforme a hora do dia (madrugada escura com os postes acesos)
        val ceu = luzDe(minuto)
        t.ceu(cx0, 0, cx1, H, ceu)
        val n = ceu.escuro
        if (n > 0f) for (j in janelas) t.ret(dx + j[0] + 1, j[1] + 1, j[2] - 2, j[3] - 2, 0xFFFFD98A.toInt(), .55f * n)
        if (ceu.postes > 0f) {
            for (q in postes) t.luz(dx + q[0] + 1, q[1] - 2, 26, 12, ceu.postes * (.8f + .4f * n))
            for (q in luzes) t.luz(dx + q[0], q[1] + 10, 14, 16, ceu.postes * .8f)
        }
        t.semRecorte()
    }

    /** O portãozinho social: grade com moldura, abre para dentro girando na dobradiça da esquerda. */
    private fun desenhaSocial(t: Tela, dx: Int) {
        val escuro = 0xFF4E5664.toInt(); val claro = 0xFF7A8494.toInt(); val luz = 0xFF9AA4B4.toInt()
        val topo = FY.toInt() - 36; val base = FY.toInt() - 1
        // soleira
        t.ret(dx + S0, base - 1, S1 - S0, 2, 0xFFB8B2A6.toInt())
        // batentes
        t.ret(dx + S0 - 1, topo - 2, 2, base - topo + 3, escuro); t.ret(dx + S1 - 1, topo - 2, 2, base - topo + 3, escuro)
        t.ret(dx + S0 - 1, topo - 2, 1, base - topo + 3, claro)
        val larg = ((S1 - S0 - 1) * (1f - .82f * social)).toInt().coerceAtLeast(2)
        val x0 = dx + S0 + 1
        val cima = topo + (social * 3f).toInt()   // girando para dentro, a folha "sobe" um pouco
        // folha
        t.ret(x0, cima, larg, 2, escuro); t.ret(x0, base - 3, larg, 2, escuro); t.ret(x0, (cima + base) / 2, larg, 2, escuro)
        t.ret(x0, cima, 1, base - cima - 1, escuro); t.ret(x0 + larg - 1, cima, 1, base - cima - 1, escuro)
        val passo = (3f * (1f - .82f * social)).coerceAtLeast(1f)
        var bx = x0 + passo
        while (bx < x0 + larg - 1) { t.ret(bx.toInt(), cima + 2, 1, base - cima - 5, claro); bx += passo }
        t.ret(x0, cima, larg, 1, luz)
        // fechadura
        if (larg > 6) t.ret(x0 + larg - 4, (cima + base) / 2 - 3, 2, 3, if (socialLiberado) 0xFF7CFF8A.toInt() else 0xFF2A2E36.toInt())
    }

    // ---------- roteiros prontos ----------

    /** Pedestre vai do ponto onde está até a porta do prédio, passando pelo portão. */
    fun roteiroEntraAPe(a: Ator) {
        a.vel = 34f
        a.roteiro(*pelaSocial(false))
        a.roteiro(
            Vai(SX, 104f), Vai(PORTA_X, 66f), Vai(PORTA_X, PORTA_Y + 2f), Vira(0), Faz { somPorta() }, Fade(0f, 3f),
            Faz { it.fim = true; chegou(it.id) },
        )
    }

    /** Carro sobe a rampa, espera o portão, entra e estaciona numa vaga do pátio. */
    fun roteiroEntraDeCarro(a: Ator) {
        a.vel = 42f
        val v = vagaLivre(a.id)
        if (v >= 0) { reservadas.add(v); reservaPor[a.id] = v }
        val vx = if (v >= 0) VAGAS[v].toFloat() else 210f
        a.roteiro(
            Vai(GX, 164f), Vira(0), Faz { pede(it.id) }, Ate { aberto },
            Vai(GX, 104f, 30f), Faz { solta(it.id) }, Vai(vx, 104f, 30f), Vai(vx, VAGA_Y, 20f), Vira(0),
            Faz { som(Som.veiculo(it.carro) + "_estaciona") },
            Faz { if (v >= 0) { reservadas.remove(v); reservaPor.remove(it.id); estaciona(v, it.id, it.carro ?: "prata") }; it.fim = true; desce(it, vx) },
        )
    }

    /** Estacionou: o motorista e quem veio junto descem e vão a pé até a porta do prédio. */
    private fun desce(carro: Ator, vx: Float) {
        val quem = listOf(carro.id to carro.av) + (caronas.remove(carro.id) ?: emptyList())
        quem.forEachIndexed { i, (pid, pav) ->
            if (pav == null) { chegou(pid); return@forEachIndexed }
            val w = Ator(pid, pav, vx + (i % 3 - 1) * 7f, VAGA_Y + 8f).apply { alpha = 0f; dir = 2; vel = 36f; papel = "andando" }
            w.roteiro(Pausa(i * .35f + 1.2f), Fade(1f, 4f), Vai(w.x, 104f), Vai(PORTA_X, 66f), Vai(PORTA_X, PORTA_Y + 2f), Vira(0), Faz { somPorta() }, Fade(0f, 3f),
                Faz { it.fim = true; chegou(it.id) })
            atores.add(w)
        }
    }

    /** Pessoa sai do prédio, passa pelo portão e vai embora pela calçada. */
    fun saiAPe(id: String, av: Avatar, esquerda: Boolean) {
        atores.removeAll { it.id == id }
        val a = Ator(id, av, PORTA_X, PORTA_Y + 2f).apply { alpha = 0f; dir = 2; vel = 32f; papel = "saindo" }
        a.roteiro(
            Faz { somPorta() }, Fade(1f, 3f), Vai(PORTA_X, 66f), Vai(PORTA_X, 104f), Vai(SX, 104f), *pelaSocial(true),
            Vai(SX + (if (esquerda) -12f else 12f), 148f),
            Vai(if (esquerda) -30f else W + 30f, 152f), Faz { it.fim = true },
        )
        atores.add(a)
    }

    /**
     * Saída de carro/moto, na ordem: a pessoa sai pela porta do prédio, anda até o veículo e entra;
     * o veículo dá ré para sair da vaga, se posiciona, passa pelo portão e vai embora pela rua.
     */
    fun saiDeCarro(id: String, cor: String, esquerda: Boolean, av: Avatar? = null, garupa: Avatar? = null, depois: Passo? = null,
                   caronas: List<Avatar> = emptyList()) {
        atores.removeAll { it.id == id || it.id.startsWith("$id#") }
        // se o veículo não estava numa vaga, ele fica numa agora (para a pessoa ir até ele)
        var v = vagaDe(id)
        if (v < 0) { v = vagaLivre(id); if (v >= 0) estaciona(v, id, cor) }
        val fy = if (esquerda) FAIXA_ESQ else FAIXA_DIR
        val vx = if (v >= 0) VAGAS[v].toFloat() else 210f
        val vy = if (v >= 0) VAGA_Y else 104f
        fun parte(): Ator {
            val a = Ator(id, av, vx, vy).apply { carro = cor; this.garupa = garupa; dir = 0; vel = 40f; papel = "saindo" }
            // entra, fecha a porta e liga o motor
            a.roteiro(Faz { som(Som.veiculo(cor) + "_liga") }, Pausa(if (Som.veiculo(cor) == "moto") .9f else 1.8f))
            if (v < 0) { a.alpha = 0f; a.roteiro(Fade(1f, 3f)) }
            else a.roteiro(Pausa(.2f), Vai(vx, 110f, 16f, re = true), Pausa(.3f))   // dá ré para sair da vaga
            a.roteiro(
                Vai(GX, 110f, 26f), Vira(2), Faz { pede(it.id) }, Ate { aberto },
                Vai(GX, 150f, 30f), Faz { solta(it.id); som(Som.veiculo(cor) + "_sai") }, Vai(GX, fy - 4f, 30f),
                Vai(if (esquerda) -60f else W + 60f, fy, 60f),
            )
            depois?.let { a.roteiro(it) }
            a.roteiro(Faz { it.fim = true })
            return a
        }
        // primeiro as pessoas: saem pela porta e vão até o veículo (ele continua estacionado), uma atrás da outra
        val quem = listOfNotNull(av) + caronas
        if (quem.isEmpty()) { desocupa(id); atores.add(parte()); return }
        val ids = quem.indices.map { if (it == 0) id else "$id#c$it" }
        for ((i, pav) in quem.withIndex()) {
            val lado = if (i == 0) 0f else if (i % 2 == 1) -8f else 8f
            val p = Ator(ids[i], pav, PORTA_X, PORTA_Y + 2f).apply { alpha = 0f; dir = 2; vel = 34f; papel = "indoProCarro" }
            p.roteiro(Pausa(i * .7f), Faz { if (i == 0) somPorta() }, Fade(1f, 3f), Vai(PORTA_X, 66f), Vai(vx + lado, 100f), Vai(vx + lado, vy + 8f), Vira(0), Fade(0f, 4f))
            if (i == 0) p.roteiro(
                Ate { atores.none { o -> o.id in ids && o !== p && !o.fim } },
                Faz { it.fim = true; desocupa(id); atores.add(parte()) },
            ) else p.roteiro(Faz { it.fim = true })
            atores.add(p)
        }
    }

}
