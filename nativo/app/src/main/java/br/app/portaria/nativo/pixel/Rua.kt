package br.app.portaria.nativo.pixel

import org.json.JSONArray
import kotlin.math.abs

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
        /** Onde quem anda a pé espera do lado de dentro do portão social (fora da faixa dos carros). */
        const val SOCIAL_DENTRO = 117f
        /** Esquina do pátio por onde quem anda a pé atravessa a faixa dos carros até a porta. */
        const val CRUZA_X = 146f
        // a faixa por onde os carros andam no pátio e a boca do portão (calçada), onde quem está a pé
        // não entra enquanto tem veículo manobrando
        private val FAIXA = floatArrayOf(0f, 84f, W.toFloat(), 112f)
        private val BOCA = floatArrayOf(GX - 30f, FY + 2f, GX + 30f, 226f)
        private val ZONA = Any()

        /** O espaço que o ator ocupa no chão (x0, y0, x1, y1) com os pés em (x, y). */
        fun caixa(a: Ator, x: Float, y: Float): FloatArray {
            val c = a.carro ?: return floatArrayOf(x - 4f, y - 3f, x + 4f, y + 1f)
            val lado = a.dir == 1 || a.dir == 3
            // o chão que o veículo ocupa (a imagem é mais alta: a parte de cima fica "atrás", na perspectiva)
            return if (Carros.moto(c)) { if (lado) floatArrayOf(x - 26f, y - 8f, x + 26f, y) else floatArrayOf(x - 8f, y - 20f, x + 8f, y) }
            else { if (lado) floatArrayOf(x - 40f, y - 12f, x + 40f, y) else floatArrayOf(x - 20f, y - 24f, x + 20f, y) }
        }
        fun bate(a: FloatArray, b: FloatArray, m: Float = 0f) = a[0] < b[2] + m && b[0] < a[2] + m && a[1] < b[3] + m && b[1] < a[3] + m
        /** Carro ou moto parado numa vaga (para conferir se encosta no vizinho). */
        fun caixaVaga(v: Int, cor: String): FloatArray {
            val x = VAGAS[v].toFloat()
            return if (Carros.moto(cor)) floatArrayOf(x - 9f, VAGA_Y - 22f, x + 9f, VAGA_Y + 1f) else floatArrayOf(x - 21f, VAGA_Y - 30f, x + 21f, VAGA_Y + 1f)
        }
    }

    val atores = ArrayList<Ator>()
    /** Avisa quando alguém que entrou chegou na porta do prédio (aí aparece lá dentro). */
    var chegou: (String) -> Unit = {}
    /** A cena dona desta rua (o som só toca se ela estiver na tela). */
    var dono: Any? = null
    /** O prédio (as janelas só ficam acesas à noite se tiver gente lá dentro). */
    var predio: Predio? = null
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

    // ---------- colisões ----------
    /**
     * Quem está usando o portão e o pátio: vários veículos podem entrar um atrás do outro (o portão fica
     * aberto para todos); saindo, um de cada vez manobra até passar o portão. Entrando e saindo não se misturam.
     */
    private val naPista = LinkedHashSet<String>()
    private val saindoPista = HashSet<String>()
    /** Veículos que ainda vão passar pelo portão (quem está a pé espera eles passarem). */
    private val passando = HashSet<String>()
    val pista: String? get() = naPista.firstOrNull()
    private fun dentro(a: Ator, z: FloatArray) = bate(caixa(a, a.x, a.y), z)
    private fun mesmo(a: Ator, b: Ator) = a.id.substringBefore('#') == b.id.substringBefore('#')
    /** O veículo pega a vez de passar pelo portão ([sai]: saindo do pátio). */
    fun pegaPista(id: String, sai: Boolean = false): Boolean {
        if (id in naPista) return true
        if (naPista.isNotEmpty()) {
            if (sai != (naPista.first() in saindoPista)) return false          // entrando e saindo não se misturam
            if (sai && passando.isNotEmpty()) return false                      // saindo: um de cada vez até passar o portão
        }
        // alguém a pé no meio da boca do portão: termina de atravessar
        if (atores.any { it.carro == null && !it.fim && it.alpha > .5f && dentro(it, BOCA) }) return false
        naPista.add(id); passando.add(id); if (sai) saindoPista.add(id)
        return true
    }
    /** Já passou pelo portão. */
    fun passou(id: String) { passando.remove(id) }
    fun soltaPista(id: String) { naPista.remove(id); passando.remove(id); saindoPista.remove(id) }

    private val bloq: (Ator, Float, Float) -> Any? = { a, x, y -> bloqueia(a, x, y) }
    /** Quem vai andar para (nx, ny) bateria em alguém? Devolve em quem (ou na zona) para ele esperar. */
    private fun bloqueia(a: Ator, nx: Float, ny: Float): Any? {
        if (a.alpha < .5f) return null
        val nova = caixa(a, nx, ny)
        if (a.carro == null) {
            // a pé: não entra na faixa do pátio nem na boca do portão enquanto um veículo manobra
            // calçada: espera os veículos passarem pelo portão
            if (bate(nova, BOCA) && !dentro(a, BOCA) &&
                (passando.isNotEmpty() || atores.any { it.carro != null && !it.fim && it.alpha > .5f && dentro(it, BOCA) })) return ZONA
            // pátio: espera quem está manobrando lá dentro (até estacionar ou passar o portão)
            if (bate(nova, FAIXA) && !dentro(a, FAIXA) && atores.any { it.carro != null && !it.fim && it.id in naPista && it.y < FY + 30f }) return ZONA
        }
        for (o in atores) {
            if (o === a || o.fim || o.alpha < .5f || mesmo(a, o)) continue
            if (a.carro == null && o.carro == null) continue      // gente a pé desvia uma da outra
            // quem está a pé esperando a vez fora da faixa não está no caminho do veículo
            if (o.carro == null && o.esperandoPor === ZONA) continue
            val oc = caixa(o, o.x, o.y)
            val m = if (a.carro == null || o.carro == null) 2f else 4f
            if (!bate(nova, oc, m)) continue
            // já encostado: pode se afastar
            if (bate(caixa(a, a.x, a.y), oc, m) && longe(nx, ny, o) > longe(a.x, a.y, o)) continue
            // esperou demais: segue (nunca trava a cena para sempre)
            if (a.tempoEsperando > 8f) continue
            return o
        }
        return null
    }
    /** Nenhum veículo em cima de onde o ator vai aparecer. */
    private fun livreEm(a: Ator) = atores.none { o -> o.carro != null && !o.fim && o !== a && bate(caixa(a, a.x, a.y), caixa(o, o.x, o.y), 6f) } &&
        atores.none { o -> o.carro != null && !o.fim && o.id in naPista && o.y < FY + 30f }
    /** Ninguém a pé andando na faixa do pátio (o veículo espera antes de entrar nela). */
    private fun faixaSemGente(a: Ator) = atores.none { o -> o.carro == null && !o.fim && o.alpha > .5f && !mesmo(a, o) && dentro(o, FAIXA) }
    private fun longe(x: Float, y: Float, o: Ator) = (x - o.x) * (x - o.x) + (y - o.y) * (y - o.y)

    /** Espera o lugar onde o veículo aparece ficar livre (para não nascer em cima de outro). */
    fun esperaLugar() = Ate { a ->
        val eu = atores.indexOf(a)
        // só espera quem chegou antes (senão os dois ficam se esperando)
        atores.withIndex().none { (i, o) -> i < eu && o.carro != null && !o.fim && o.alpha > .5f && abs(o.x - a.x) < 92f && abs(o.y - a.y) < 34f }
    }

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
        val antes = if (saindo) SOCIAL_DENTRO else 136f
        val depois = if (saindo) 134f else SOCIAL_DENTRO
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
    private val tipoReserva = HashMap<Int, String>()
    /** Cabe nesta vaga sem encostar no carro/moto das vagas do lado? */
    fun cabe(v: Int, cor: String): Boolean {
        val c = caixaVaga(v, cor)
        for (j in listOf(v - 1, v + 1)) {
            if (j !in vagas.indices || j / 4 != v / 4) continue
            val outro = vagas[j]?.second ?: tipoReserva[j] ?: continue
            if (bate(c, caixaVaga(j, outro), 1f)) return false
        }
        return true
    }
    fun vagaLivre(id: String, cor: String = "prata"): Int {
        vagaDe(id).let { if (it >= 0) return it }
        val ordem = listOf(3, 4, 2, 5, 1, 6, 0, 7)
        return ordem.firstOrNull { vagas[it] == null && it !in reservadas && cabe(it, cor) } ?: -1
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
            if (m >= 0 && atual != m && vagas[m] == null && cabe(m, cor)) { if (atual >= 0) vagas[atual] = null; vagas[m] = id to cor; continue }
            if (atual >= 0) continue
            val v = vagaLivre(id, cor); if (v >= 0) vagas[v] = id to cor
        }
    }

    fun passo(dt: Float) {
        tempo += dt
        val antes = abertura
        for (a in atores) a.bloqueio = bloq
        for (id in naPista.toList()) if (atores.none { it.id == id && !it.fim }) soltaPista(id)
        // reserva de vaga de quem desistiu no caminho
        val ri = reservaPor.entries.iterator()
        while (ri.hasNext()) { val (id, v) = ri.next(); if (ator(id) == null) { reservadas.remove(v); tipoReserva.remove(v); ri.remove() } }
        for (a in atores.toList()) a.passo(dt)   // cópia: um passo pode pôr gente nova na cena
        atores.removeAll { it.fim }
        querem.retainAll(atores.map { it.id }.toSet())
        if (auto && querem.isNotEmpty()) { autoT += dt; if (autoT > .5f) liberado = true } else autoT = 0f
        if (querem.isEmpty() && passando.isEmpty()) liberado = false
        // portão social: na tela de saída a trava solta sozinha
        queremSocial.retainAll(atores.map { it.id }.toSet())
        if (queremSocial.isEmpty()) { socialLiberado = false; empurrando = false }
        if (auto && queremSocial.isNotEmpty() && !socialLiberado) { socialT += dt; if (socialT > .5f) { socialT = 0f; abrirSocial() } } else socialT = 0f
        val sAntes = social
        social = if (empurrando) (social + dt * 2.2f).coerceAtMost(1f) else (social - dt * 2.6f).coerceAtLeast(0f)
        if (sAntes > 0f && social == 0f) som("social_fecha")
        if (liberado && (querem.isNotEmpty() || passando.isNotEmpty())) { abertura = (abertura + dt * .6f).coerceAtMost(1f); fechaEm = 1.4f }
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
        val acesas = predio?.luz ?: 1f
        if (n > 0f && acesas > 0f) for (j in janelas) t.ret(dx + j[0] + 1, j[1] + 1, j[2] - 2, j[3] - 2, 0xFFFFD98A.toInt(), .55f * n * acesas)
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
            Vai(CRUZA_X, SOCIAL_DENTRO), Vai(PORTA_X, 66f), Vai(PORTA_X, PORTA_Y + 2f), Vira(0), Faz { somPorta() }, Fade(0f, 3f),
            Faz { it.fim = true; chegou(it.id) },
        )
    }

    /** Pedaço do caminho de quem chega pela rua: espera a vez na faixa antes de virar para o portão. */
    fun esperaVez(sai: Boolean = false) = Ate { pegaPista(it.id, sai) }

    /** Carro sobe a rampa, espera o portão, entra e estaciona numa vaga do pátio. */
    fun roteiroEntraDeCarro(a: Ator) {
        a.vel = 42f
        val cor = a.carro ?: "prata"
        val v = vagaLivre(a.id, cor)
        if (v >= 0) { reservadas.add(v); reservaPor[a.id] = v; tipoReserva[v] = cor }
        val vx = if (v >= 0) VAGAS[v].toFloat() else 210f
        a.roteiro(
            esperaVez(), Vai(GX, 164f), Vira(0), Faz { pede(it.id) }, Ate { aberto }, Ate { faixaSemGente(it) },
            Vai(GX, 104f, 30f), Faz { solta(it.id); passou(it.id) }, Vai(vx, 104f, 30f), Vai(vx, VAGA_Y, 20f), Vira(0),
            Faz { som(Som.veiculo(it.carro) + "_estaciona") },
            Faz {
                if (v >= 0) { reservadas.remove(v); reservaPor.remove(it.id); tipoReserva.remove(v); estaciona(v, it.id, cor) }
                it.fim = true; soltaPista(it.id); desce(it, vx)
            },
        )
    }

    /** Estacionou: o motorista e quem veio junto descem e vão a pé até a porta do prédio. */
    private fun desce(carro: Ator, vx: Float) {
        val quem = listOf(carro.id to carro.av) + (caronas.remove(carro.id) ?: emptyList())
        quem.forEachIndexed { i, (pid, pav) ->
            if (pav == null) { chegou(pid); return@forEachIndexed }
            val w = Ator(pid, pav, vx + (i % 3 - 1) * 7f, VAGA_Y + 8f).apply { alpha = 0f; dir = 2; vel = 36f; papel = "andando" }
            // anda pela frente dos carros estacionados (sem passar por dentro deles) até a porta
            w.roteiro(Pausa(i * .35f + 1.2f), Ate { livreEm(it) }, Fade(1f, 4f), Vai(w.x, 100f), Vai(w.x.coerceIn(CRUZA_X, GX + 24f), 100f), Vai(PORTA_X, 66f), Vai(PORTA_X, PORTA_Y + 2f), Vira(0), Faz { somPorta() }, Fade(0f, 3f),
                Faz { it.fim = true; chegou(it.id) })
            atores.add(w)
        }
    }

    /** Pessoa sai do prédio, passa pelo portão e vai embora pela calçada. */
    fun saiAPe(id: String, av: Avatar, esquerda: Boolean) {
        atores.removeAll { it.id == id }
        val a = Ator(id, av, PORTA_X, PORTA_Y + 2f).apply { alpha = 0f; dir = 2; vel = 32f; papel = "saindo" }
        a.roteiro(
            Faz { somPorta() }, Fade(1f, 3f), Vai(PORTA_X, 66f), Vai(CRUZA_X, SOCIAL_DENTRO), *pelaSocial(true),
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
        if (v < 0) { v = vagaLivre(id, cor); if (v >= 0) estaciona(v, id, cor) }
        val fy = if (esquerda) FAIXA_ESQ else FAIXA_DIR
        val vx = if (v >= 0) VAGAS[v].toFloat() else 210f
        val vy = if (v >= 0) VAGA_Y else 104f
        fun parte(): Ator {
            val a = Ator(id, av, vx, vy).apply { carro = cor; this.garupa = garupa; dir = 0; vel = 40f; papel = "saindo" }
            // entra, fecha a porta e liga o motor
            a.roteiro(Faz { som(Som.veiculo(cor) + "_liga") }, Pausa(if (Som.veiculo(cor) == "moto") .9f else 1.8f), esperaVez(sai = true), Ate { faixaSemGente(it) })
            if (v < 0) { a.alpha = 0f; a.roteiro(Fade(1f, 3f)) }
            else a.roteiro(Pausa(.2f), Vai(vx, 110f, 16f, re = true), Pausa(.3f))   // dá ré para sair da vaga
            a.roteiro(
                Vai(GX, 110f, 26f), Vira(2), Faz { pede(it.id) }, Ate { aberto },
                Vai(GX, 150f, 30f), Faz { solta(it.id); passou(it.id); som(Som.veiculo(cor) + "_sai") }, Vai(GX, fy - 4f, 30f), Faz { soltaPista(it.id) },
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
            p.roteiro(Pausa(i * .7f), Faz { if (i == 0) somPorta() }, Fade(1f, 3f), Vai(PORTA_X, 66f), Vai((vx + lado).coerceIn(CRUZA_X, GX + 24f), 100f),
                Vai(vx + lado, 100f), Vai(vx + lado, vy + 8f), Vira(0), Fade(0f, 4f))
            if (i == 0) p.roteiro(
                Ate { atores.none { o -> o.id in ids && o !== p && !o.fim } },
                Faz { it.fim = true; desocupa(id); atores.add(parte()) },
            ) else p.roteiro(Faz { it.fim = true })
            atores.add(p)
        }
    }

}
