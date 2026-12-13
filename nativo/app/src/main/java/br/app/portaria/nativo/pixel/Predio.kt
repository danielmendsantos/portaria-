package br.app.portaria.nativo.pixel

import org.json.JSONArray
import org.json.JSONObject
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Quem está dentro da empresa. */
class Dentro(val id: String, val av: Avatar, val visitante: Boolean)

/**
 * Tela de entrada: o prédio da empresa por dentro, com vários andares (escritório, refeitório,
 * depósito, oficina de geradores e o pátio). Cada pessoa escolhe sozinha o que fazer e, de vez
 * em quando, desce pela portinha de baixo e aparece em outro andar.
 *
 * Só aparece quem está no QTH. Na oficina de geradores só entram homens.
 */
class Predio : Cena {
    companion object {
        const val W = 360
        const val H = 264
        val IDS = listOf("escritorio", "refeitorio", "deposito", "geradores", "patio")
        private const val FECHA = .32f   // tempo das portas grandes fechando/abrindo
        private const val ESPERA = .5f   // tempo fechadas, mostrando o nome do andar
    }

    override val w = W
    override val h = H

    internal val r = Random(21)
    internal val info = HashMap<String, Dentro>()
    val andares: List<Andar> = IDS.map { Andar(it, this) }
    var atual = 0; private set
    internal var minuto = minutoAgora()
    private var iniciado = false
    /** Quem entrou mas ainda está lá fora, indo do portão até a porta do prédio. */
    val aCaminho = HashSet<String>()
    /** Avisa quando alguém sai pela porta da frente (aí aparece saindo pelo portão). */
    var saiu: (String) -> Unit = {}
    private var ultima: List<Dentro> = emptyList()
    /** Cores dos carros e motos de quem está dentro da empresa (só eles aparecem estacionados no pátio). */
    var carros: List<String> = emptyList()

    /** Luzes de dentro: 1 acesas, 0 apagadas (apagam quando não tem mais ninguém na empresa). */
    var luz = 1f; private set
    private var vazioHa = 0f
    private var luzIniciada = false
    /** Ninguém dentro da empresa (nem chegando pela porta). */
    val vazio get() = aCaminho.isEmpty() && andares.all { a -> a.gente.none { !it.fim } }

    // portas grandes da troca de andar (só de quem está olhando)
    private var destino = -1
    private var trans = -1f

    /** Vai mostrar outro andar. Com [animado], as portas fecham e abrem. */
    fun vaiPara(i: Int, animado: Boolean = true) {
        val n = Math.floorMod(i, andares.size)
        if (n == atual && trans < 0f) return
        if (!animado) { atual = n; destino = -1; trans = -1f; return }
        destino = n
        if (trans < 0f) trans = 0f
    }

    fun andarDe(id: String): Andar? = andares.firstOrNull { a -> a.gente.any { it.id == id && it.papel != "saindo" } }

    /** Quantas pessoas estão em cada andar agora. */
    fun quantos(i: Int) = andares[i].gente.count { !it.fim && it.papel != "saindo" }

    // ---------- para onde cada um vai ----------
    private fun peso(a: Andar, d: Dentro): Int {
        val vis = d.visitante
        val almoco = minuto in 690..810
        val base = when (a.id) {
            "escritorio" -> if (vis) 40 else 30
            "refeitorio" -> if (almoco) 80 else if (vis) 18 else 12
            "deposito" -> if (vis) 8 else 18
            "geradores" -> if (vis) 4 else 26
            else -> if (vis) 30 else 14
        }
        if (a.soHomens && d.av.fem) return 0
        if (a.gente.size >= a.capacidade) return 0
        return base
    }

    internal fun sorteiaAndar(d: Dentro, exceto: Andar? = null): Andar? {
        val ps = andares.map { if (it === exceto) 0 else peso(it, d) }
        val tot = ps.sum(); if (tot <= 0) return null
        var k = r.nextInt(tot)
        for ((i, p) in ps.withIndex()) { k -= p; if (k < 0) return andares[i] }
        return null
    }

    /** Atualiza quem está dentro: quem chegou entra pela porta da frente, quem saiu vai embora. */
    fun sync(lista: List<Dentro>) {
        val ids = lista.map { it.id }.toSet()
        ultima = lista
        aCaminho.retainAll(ids)
        for (an in andares) for (a in an.gente) if (a.id !in ids && a.papel != "saindo") an.vaiEmbora(a)
        for (d in lista) {
            info[d.id] = d
            if (d.id in aCaminho) continue
            val onde = andarDe(d.id)
            if (onde != null) { onde.gente.first { it.id == d.id && it.papel != "saindo" }.av = d.av; continue }
            for (an in andares) an.gente.removeAll { it.id == d.id }
            if (!iniciado) {
                // quando o app abre, cada um já está em algum andar, no meio de alguma coisa
                val an = sorteiaAndar(d) ?: andares[0]
                an.comecaNoMeio(d)
            } else andares[0].chegaPelaEntrada(d)
        }
        iniciado = true
    }

    /** Chegou na porta do prédio: entra pela porta da frente do escritório. */
    fun chegou(id: String) {
        if (!aCaminho.remove(id)) return
        val d = ultima.firstOrNull { it.id == id } ?: return
        for (an in andares) an.gente.removeAll { it.id == id }
        andares[0].chegaPelaEntrada(d)
    }

    /** Se a pessoa aparece em algum andar (andando, sentada ou passando de um andar para outro). */
    fun temGente(id: String) = andares.any { a -> a.gente.any { it.id == id && !it.fim } }

    override fun passo(dt: Float) {
        for (a in andares) a.passo(dt)
        // o último saiu: uns segundos depois as luzes apagam; alguém chegou: acendem
        if (vazio) vazioHa += dt else vazioHa = 0f
        val alvo = if (vazioHa > 2.5f) 0f else 1f
        if (!luzIniciada && iniciado) { luzIniciada = true; luz = if (vazio) 0f else 1f }
        luz = if (alvo > luz) minOf(alvo, luz + dt * 3f) else maxOf(alvo, luz - dt * 1.5f)
        if (trans >= 0f) {
            val antes = trans
            trans += dt
            if (antes < FECHA + ESPERA / 2 && trans >= FECHA + ESPERA / 2 && destino >= 0) atual = destino
            if (trans >= FECHA * 2 + ESPERA) { trans = -1f; destino = -1 }
        }
    }

    override fun desenha(t: Tela, minuto: Int) {
        this.minuto = minuto
        t.semRecorte()
        andares[atual].desenha(t, minuto)
        if (trans >= 0f) {
            val c = when {
                trans < FECHA -> trans / FECHA
                trans < FECHA + ESPERA -> 1f
                else -> 1f - (trans - FECHA - ESPERA) / FECHA
            }.coerceIn(0f, 1f)
            val e = c * c * (3 - 2 * c)
            val off = ((1f - e) * W / 2).toInt()
            Arte.img("cena/andares/porta_esq.png")?.let { t.img(it, -off, 0) }
            Arte.img("cena/andares/porta_dir.png")?.let { t.img(it, W / 2 + off, 0) }
            if (c >= .999f && destino >= 0) Arte.img("cena/andares/placa_${IDS[destino]}.png")?.let { t.img(it, W / 2 - it.w / 2, 104) }
        }
    }
}

/** Um andar do prédio (ou o pátio): fundo, móveis, lugares e a portinha para os outros andares. */
class Andar(val id: String, private val predio: Predio) {
    private class Spot(val tipo: String, val x: Float, val y: Float, val dir: Int, val ax: Float, val ay: Float) { var dono: String? = null }
    private class Prop(val img: String, val x: Int, val y: Int, val base: Float)
    private class Porta(val cima: Boolean, val x: Int, val y: Int, val w: Int, val h: Int, val cor: Int,
                        val ax: Float, val ay: Float, val ex: Float, val ey: Float)

    private val r get() = predio.r
    val gente = ArrayList<Ator>()
    var abertura = 0f; private set
    private var tSom = -9f
    private var tAgora = 0f
    /** Só faz barulho o andar que está na tela. */
    private fun som(nome: String) { if (predio.andares.getOrNull(predio.atual) === this) Som.toca(nome, predio) }
    private fun somPorta() { if (tAgora - tSom > 1.6f) { tSom = tAgora; som("porta") } }

    private val fundo = if (id == "escritorio") "cena/escritorio.png" else "cena/andares/$id.png"
    private val info: JSONObject by lazy { Arte.json(if (id == "escritorio") "cena/escritorio.json" else "cena/andares/$id.json") }
    val nome: String by lazy { info.optString("nome", id.uppercase()) }
    val soHomens: Boolean by lazy { info.optBoolean("soHomens", false) }
    private val fora: Boolean by lazy { info.optBoolean("fora", false) }

    private val spots: List<Spot> by lazy {
        val a = info.optJSONArray("spots") ?: JSONArray()
        (0 until a.length()).map {
            val o = a.getJSONObject(it); val x = o.getDouble("x").toFloat(); val y = o.getDouble("y").toFloat(); val t = o.getString("t")
            val ax = if (o.has("ax")) o.getDouble("ax").toFloat() else x
            val ay = if (o.has("ay")) o.getDouble("ay").toFloat() else if (t == "mesa") y - 9f else y
            Spot(t, x, y, o.optInt("d", 2), ax, ay)
        }
    }
    val capacidade: Int by lazy { spots.count { it.tipo != "passeio" && it.tipo != "banheiro" } + 6 }
    private val props: List<Prop> by lazy {
        val a = info.optJSONArray("props") ?: JSONArray()
        (0 until a.length()).map {
            val o = a.getJSONObject(it); val im = o.getString("img")
            Prop(if ('/' in im) "cena/$im.png" else "cena/esc/$im.png", o.getInt("x"), o.getInt("y"), o.getDouble("base").toFloat())
        }
    }
    private fun lista(k: String): List<IntArray> {
        val a = info.optJSONArray(k) ?: return emptyList()
        return (0 until a.length()).map { i -> val q = a.getJSONArray(i); IntArray(q.length()) { q.getInt(it) } }
    }
    private val janelas by lazy { lista("janelas") }
    private val luzes by lazy { lista("luzes") }
    private fun par(k: String): IntArray? = info.optJSONArray(k)?.let { a -> intArrayOf(a.optInt(0), a.optInt(1)) }
    private val entrada by lazy { par("entrada") }
    private val relogio by lazy { par("relogio") }
    private val piso by lazy { par("piso") ?: intArrayOf(62, Predio.H - 4) }
    private val porta: Porta? by lazy {
        info.optJSONObject("porta")?.let { o ->
            Porta(o.optString("tipo") == "cima", o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"), C.hex(o.optString("cor", "#c8ced6")),
                o.getDouble("ax").toFloat(), o.getDouble("ay").toFloat(), o.getDouble("ex").toFloat(), o.getDouble("ey").toFloat())
        }
    }

    // ---------- mapa para andar sem atravessar os móveis ----------
    private val CEL = 6
    private val GW = Predio.W / CEL
    private val GH = Predio.H / CEL
    private val bloq: BooleanArray by lazy {
        val b = BooleanArray(GW * GH)
        val rs = lista("bloq")
        for (j in 0 until GH) for (i in 0 until GW) {
            val cx = i * CEL + CEL / 2; val cy = j * CEL + CEL / 2
            b[j * GW + i] = cy < piso[0] || cy > piso[1] || cx < 4 || cx > Predio.W - 4 ||
                rs.any { q -> cx >= q[0] - 5 && cx < q[0] + q[2] + 5 && cy >= q[1] - 2 && cy < q[1] + q[3] + 3 }
        }
        b
    }

    private fun livre(i: Int, j: Int) = i in 0 until GW && j in 0 until GH && !bloq[j * GW + i]

    private fun celPerto(x: Float, y: Float): Int {
        val ci = (x / CEL).toInt().coerceIn(0, GW - 1); val cj = (y / CEL).toInt().coerceIn(0, GH - 1)
        for (raio in 0..12) for (dj in -raio..raio) for (di in -raio..raio) {
            if (maxOf(abs(di), abs(dj)) != raio) continue
            if (livre(ci + di, cj + dj)) return (cj + dj) * GW + ci + di
        }
        return cj * GW + ci
    }

    private fun visivel(x0: Float, y0: Float, x1: Float, y1: Float): Boolean {
        val d = hypot(x1 - x0, y1 - y0); val n = (d / 2f).toInt() + 1
        for (k in 0..n) {
            val x = x0 + (x1 - x0) * k / n; val y = y0 + (y1 - y0) * k / n
            if (!livre((x / CEL).toInt(), (y / CEL).toInt())) return false
        }
        return true
    }

    /** Caminho (A*) de (x0,y0) até (x1,y1), já simplificado. */
    private fun caminho(x0: Float, y0: Float, x1: Float, y1: Float): List<Pair<Float, Float>> {
        val a = celPerto(x0, y0); val b = celPerto(x1, y1)
        val g = FloatArray(GW * GH) { Float.MAX_VALUE }; val de = IntArray(GW * GH) { -1 }
        val fechado = BooleanArray(GW * GH)
        fun h(c: Int) = hypot(((c % GW) - (b % GW)).toFloat(), ((c / GW) - (b / GW)).toFloat())
        val q = PriorityQueue<Pair<Float, Int>>(compareBy { it.first })
        g[a] = 0f; q.add(h(a) to a)
        while (q.isNotEmpty()) {
            val c = q.poll().second
            if (c == b) break
            if (fechado[c]) continue
            fechado[c] = true
            val ci = c % GW; val cj = c / GW
            for (dj in -1..1) for (di in -1..1) {
                if (di == 0 && dj == 0) continue
                val ni = ci + di; val nj = cj + dj
                if (!livre(ni, nj)) continue
                if (di != 0 && dj != 0 && (!livre(ci + di, cj) || !livre(ci, cj + dj))) continue
                val n = nj * GW + ni
                val ng = g[c] + if (di != 0 && dj != 0) 1.414f else 1f
                if (ng < g[n]) { g[n] = ng; de[n] = c; q.add((ng + h(n)) to n) }
            }
        }
        val cels = ArrayList<Int>()
        var c = b
        if (de[b] == -1 && a != b) return listOf(x1 to y1)
        while (c != -1 && c != a) { cels.add(c); c = de[c] }
        cels.reverse()
        val pts = ArrayList<Pair<Float, Float>>()
        for (k in cels) pts.add((k % GW * CEL + CEL / 2f) to (k / GW * CEL + CEL / 2f))
        pts.add(x1 to y1)
        val out = ArrayList<Pair<Float, Float>>()
        var px = x0; var py = y0; var i = 0
        while (i < pts.size) {
            var j = pts.size - 1
            while (j > i && !visivel(px, py, pts[j].first, pts[j].second)) j--
            out.add(pts[j]); px = pts[j].first; py = pts[j].second; i = j + 1
        }
        return out
    }

    // ---------- o que cada um faz ----------
    private fun pesos(vis: Boolean): Map<String, Int> = if (vis) mapOf(
        "sofa" to 30, "banco" to 25, "agua" to 10, "cafe" to 12, "passeio" to 14, "janela" to 8, "quadro" to 4, "banheiro" to 4,
        "comer" to 35, "buffet" to 10, "atendido" to 30, "carro" to 10, "conversa" to 14, "confere" to 4,
    ) else mapOf(
        "mesa" to 48, "cafe" to 10, "agua" to 9, "passeio" to 8, "janela" to 5, "quadro" to 5, "impressora" to 6, "banheiro" to 4, "sofa" to 5,
        "comer" to 40, "buffet" to 10, "geladeira" to 5, "conserta" to 45, "bancada" to 30, "prateleira" to 30, "confere" to 16,
        "balcao" to 22, "banco" to 20, "carro" to 8, "conversa" to 12,
    )

    private fun escolhe(a: Ator): Spot? {
        val vis = predio.info[a.id]?.visitante == true
        // sem carro estacionado ninguém vai mexer em carro
        val tem = spots.map { it.tipo }.toSet().let { if (predio.carros.isEmpty()) it - "carro" else it }
        val pesos = pesos(vis).filterKeys { it in tem }
        val tot = pesos.values.sum(); if (tot <= 0) return null
        repeat(4) {
            var k = r.nextInt(tot)
            val tipo = pesos.entries.first { e -> k -= e.value; k < 0 }.key
            val livres = spots.filter { it.tipo == tipo && it.dono == null }
            if (livres.isNotEmpty()) {
                // funcionário prefere sempre a mesma mesa
                if (tipo == "mesa") {
                    val minha = spots.filter { it.tipo == "mesa" }.let { m -> m[Math.floorMod(a.id.hashCode(), m.size)] }
                    if (minha.dono == null) return minha
                }
                return livres[r.nextInt(livres.size)]
            }
        }
        return null
    }

    private fun duracao(tipo: String) = when (tipo) {
        "mesa" -> 18f + r.nextFloat() * 40f
        "comer" -> 22f + r.nextFloat() * 30f
        "conserta" -> 16f + r.nextFloat() * 30f
        "bancada", "balcao" -> 14f + r.nextFloat() * 24f
        "prateleira", "confere" -> 6f + r.nextFloat() * 14f
        "sofa" -> 10f + r.nextFloat() * 25f
        "banco" -> 8f + r.nextFloat() * 20f
        "conversa", "carro" -> 6f + r.nextFloat() * 14f
        "banheiro" -> 8f + r.nextFloat() * 12f
        "passeio" -> 1f + r.nextFloat() * 3f
        else -> 3f + r.nextFloat() * 6f
    }

    private fun senta(s: Spot) = s.tipo == "mesa" || s.tipo == "sofa" || s.tipo == "banco" || s.tipo == "comer"
    private fun trabalha(s: Spot) = s.tipo == "conserta" || s.tipo == "bancada" || s.tipo == "prateleira"

    /** Monta o roteiro: andar até o lugar, ficar lá um tempo e liberar. Às vezes vai para outro andar. */
    private fun planeja(a: Ator) {
        val d = predio.info[a.id]
        if (d != null && porta != null && r.nextFloat() < .14f) {
            val outro = predio.sorteiaAndar(d, exceto = this)
            if (outro != null) { saiPelaPorta(a, outro); return }
        }
        // ninguém fica num andar que não é para ele (ex.: mulher na oficina)
        if (d != null && soHomens && d.av.fem && porta != null) { predio.sorteiaAndar(d, this)?.let { saiPelaPorta(a, it); return } }
        val s = escolhe(a) ?: return a.roteiro(Pausa(2f + r.nextFloat() * 3f))
        s.dono = a.id
        a.spot = spots.indexOf(s)
        for ((x, y) in caminho(a.x, a.y, s.ax, s.ay)) a.roteiro(Vai(x, y))
        if (s.ax != s.x || s.ay != s.y) a.roteiro(Vai(s.x, s.y, 14f))
        fica(a, s, duracao(s.tipo))
    }

    private fun libera(s: Spot) = Faz { s.dono = null; it.spot = -1 }

    private fun fica(a: Ator, s: Spot, tempo: Float) {
        when {
            senta(s) -> a.roteiro(
                Faz { it.pose = Pose.SENTADO; it.dir = s.dir }, Pausa(tempo),
                Faz { it.pose = Pose.EM_PE }, Vai(s.ax, s.ay + if (s.tipo == "sofa" || (s.tipo == "banco" && s.ax == s.x && s.ay == s.y)) 6f else 0f, 14f), libera(s),
            )
            trabalha(s) -> a.roteiro(
                Vira(s.dir), Faz { it.pose = Pose.APERTANDO }, Pausa(tempo), Faz { it.pose = Pose.EM_PE }, libera(s),
            )
            s.tipo == "banheiro" -> a.roteiro(
                Vira(0), Fade(0f, 3f), Pausa(tempo), Fade(1f, 3f), Vai(s.x, s.y + 10f, 20f), libera(s),
            )
            s.tipo == "passeio" -> a.roteiro(
                Vira(r.nextInt(4)), Pausa(tempo / 2), Vira(r.nextInt(4)), Pausa(tempo / 2), libera(s),
            )
            else -> a.roteiro(Vira(s.dir), Pausa(tempo), libera(s))
        }
    }

    /** Anda até a portinha, ela abre, a pessoa passa e aparece no outro andar. */
    private fun saiPelaPorta(a: Ator, outro: Andar) {
        val p = porta ?: return
        for ((x, y) in caminho(a.x, a.y, p.ax, p.ay)) a.roteiro(Vai(x, y))
        a.roteiro(
            Vai(p.ax, p.ay), Faz { it.papel = "porta"; it.dir = if (p.cima) 0 else 2 }, Ate { abertura > .9f },
            Vai(p.ex, p.ey, 18f), Fade(0f, 5f),
            Faz { it.papel = ""; it.fim = true; outro.recebe(it) },
        )
    }

    /** Alguém chegando de outro andar pela portinha. */
    fun recebe(de: Ator) {
        val p = porta
        val a = Ator(de.id, de.av, p?.ex ?: 180f, p?.ey ?: 200f).apply { vel = de.vel; alpha = 0f; dir = if (p?.cima == true) 2 else 0; papel = "porta" }
        if (p == null) { a.alpha = 1f; a.papel = "" } else
            a.roteiro(Ate { abertura > .9f }, Fade(1f, 5f), Vai(p.ax, p.ay, 18f), Faz { it.papel = "" }, Vai(p.ax, p.ay + if (p.cima) 10f else -10f))
        gente.add(a)
    }

    /** Quando o app abre, a pessoa já está no meio de alguma coisa. */
    fun comecaNoMeio(d: Dentro) {
        val a = Ator(d.id, d.av, 0f, 0f).apply { vel = 24f + r.nextFloat() * 8f }
        gente.add(a)
        val s = escolhe(a)
        if (s == null) {
            val p = spots.filter { it.tipo == "passeio" }.let { if (it.isEmpty()) spots else it }.random(r); a.x = p.x; a.y = p.y
        } else { s.dono = a.id; a.spot = spots.indexOf(s); a.x = s.x; a.y = s.y; fica(a, s, r.nextFloat() * duracao(s.tipo)) }
    }

    /** Acabou de entrar na empresa: entra pela porta da frente do escritório. */
    fun chegaPelaEntrada(d: Dentro) {
        val e = entrada ?: intArrayOf(porta?.ax?.toInt() ?: 180, porta?.ay?.toInt() ?: 200)
        val a = Ator(d.id, d.av, e[0].toFloat(), e[1].toFloat()).apply { vel = 24f + r.nextFloat() * 8f; alpha = 0f; dir = 2; papel = "chegando" }
        a.roteiro(Faz { somPorta() }, Fade(1f, 2.5f), Vai(e[0].toFloat(), e[1] + 16f), Faz { it.papel = "" })
        gente.add(a)
    }

    /** Foi embora da empresa: sai pela porta da frente (ou pela portinha, se está em outro andar). */
    fun vaiEmbora(a: Ator) {
        a.fila.clear()
        if (a.spot in spots.indices) {
            val s = spots[a.spot]; s.dono = null
            if (a.pose == Pose.SENTADO) { a.pose = Pose.EM_PE; a.roteiro(Vai(s.ax, s.ay + if (s.tipo == "sofa") 6f else 0f, 16f)) }
            if (s.tipo == "banheiro" && a.alpha < 1f) a.roteiro(Fade(1f, 3f), Vai(s.x, s.y + 10f, 20f))
        }
        if (a.pose == Pose.APERTANDO) a.pose = Pose.EM_PE
        if (a.alpha < 1f && a.papel == "porta") a.roteiro(Fade(1f, 5f))
        a.spot = -1; a.papel = "saindo"; a.vel = 34f
        rotaSaida(a)
    }

    /**
     * Caminho de quem está indo embora: no escritório, até a porta da frente; nos outros andares,
     * até a portinha, e de lá passa pelo escritório até a porta da frente.
     */
    private fun rotaSaida(a: Ator) {
        val (sx, sy) = a.fila.lastOrNull()?.let { (it as? Vai)?.let { v -> v.x to v.y } } ?: (a.x to a.y)
        val e = entrada
        val p = porta
        val escritorio = predio.andares[0]
        if (e != null) {
            for ((x, y) in caminho(sx, sy, e[0].toFloat(), e[1] + 10f)) a.roteiro(Vai(x, y))
            a.roteiro(Vai(e[0].toFloat(), e[1].toFloat()), Vira(0), Faz { somPorta() }, Fade(0f, 2.5f), Faz { it.fim = true; predio.saiu(it.id) })
        } else if (p != null && escritorio !== this) {
            for ((x, y) in caminho(sx, sy, p.ax, p.ay)) a.roteiro(Vai(x, y))
            a.roteiro(Vai(p.ax, p.ay), Faz { it.dados = 1 }, Ate { abertura > .9f }, Vai(p.ex, p.ey, 18f), Fade(0f, 5f),
                Faz { it.fim = true; escritorio.recebeSaindo(it) })
        } else a.roteiro(Fade(0f, 2.5f), Faz { it.fim = true; predio.saiu(it.id) })
    }

    /** Vem de outro andar indo embora: passa pela portinha e atravessa até a porta da frente. */
    fun recebeSaindo(de: Ator) {
        val p = porta
        val e = entrada
        val a = Ator(de.id, de.av, p?.ex ?: e?.get(0)?.toFloat() ?: 180f, p?.ey ?: e?.get(1)?.toFloat() ?: 200f)
            .apply { vel = 34f; alpha = 0f; dir = if (p?.cima == true) 2 else 0; papel = "saindo" }
        if (p != null) { a.dados = 1; a.roteiro(Ate { abertura > .9f }, Fade(1f, 5f), Vai(p.ax, p.ay, 18f), Faz { it.dados = 0 }) }
        else a.roteiro(Fade(1f, 4f))
        gente.add(a)
        rotaSaida(a)
    }

    fun passo(dt: Float) {
        for (a in gente) {
            a.passo(dt)
            if (a.livre && !a.fim && a.papel != "saindo") planeja(a)
        }
        gente.removeAll { it.fim }
        val quer = gente.any { (it.papel == "porta") || (it.papel == "saindo" && it.dados == 1) }
        tAgora += dt
        if (quer && abertura == 0f) som("portinha")
        abertura = if (quer) minOf(1f, abertura + dt * 3f) else maxOf(0f, abertura - dt * 2f)
    }

    private fun folhas(t: Tela, p: Porta) {
        val meia = p.w / 2
        val c = ((1f - abertura) * meia).toInt()
        if (c <= 0) return
        val esc = C.mix(p.cor, 0xFF1E1726.toInt(), .35f); val luz = C.mix(p.cor, 0xFFFFFFFF.toInt(), .45f)
        val al = if (p.cima) .85f else 1f
        t.ret(p.x - meia, p.y, c, p.h, p.cor, al); t.ret(p.x + meia - c, p.y, c, p.h, p.cor, al)
        t.ret(p.x - meia, p.y, c, 1, luz); t.ret(p.x + meia - c, p.y, c, 1, luz)
        t.ret(p.x - meia + c - 1, p.y, 1, p.h, esc); t.ret(p.x + meia - c, p.y, 1, p.h, esc)
        if (p.cima && c > 4) {
            t.linha(p.x - meia + 2, p.y + p.h - 4, p.x - meia + minOf(c - 2, 8), p.y + 4, luz)
            t.ret(p.x - 3, p.y + p.h / 2, 1, 5, esc); t.ret(p.x + 2, p.y + p.h / 2, 1, 5, esc)
        }
    }

    fun desenha(t: Tela, minuto: Int) {
        val bg = Arte.img(fundo)
        if (bg != null) t.img(bg, 0, 0) else t.limpa(0xFFEDE6D8.toInt())
        val n = noiteDe(minuto)
        for (j in janelas) {
            if (fora) { if (n > 0f) t.ret(j[0], j[1], j[2], j[3], 0xFFFFD878.toInt(), n * .75f) }
            else if (n > 0f) {
                t.ret(j[0], j[1], j[2], j[3], 0xFF1A2448.toInt(), n * .9f)
                for (k in 0 until 6) { val sx = j[0] + (k * 37 + j[1] * 7) % j[2]; val sy = j[1] + (k * 13) % (j[3] / 2); t.ponto(sx, sy, 0xFFFFFFFF.toInt(), n) }
            } else if (minuto in 1020..1100 || minuto in 330..420) t.ret(j[0], j[1], j[2], j[3] - 7, 0xFFFF9A50.toInt(), .3f)
        }
        relogio?.let { t.relogio(it[0], it[1], 5, minuto) }
        val p = porta
        if (p != null && p.cima) folhas(t, p)
        val l = ArrayList<Item>()
        var vaga = 0
        for (pr in props) Arte.img(pr.img)?.let { im ->
            if (pr.img.startsWith("cena/carros/")) {
                // lugar de estacionar: só aparece o carro (ou a moto) de quem realmente entrou
                val cor = predio.carros.getOrNull(vaga++) ?: return@let
                val dir = if (pr.img.endsWith("_costas.png")) 0 else 2
                l.add(Item(pr.base) { Carros.desenha(t, cor, dir, pr.x + im.w / 2, pr.y + im.h - 2) })
            } else l.add(Item(pr.base) { t.img(im, pr.x, pr.y) })
        }
        for (a in gente) l.add(Item(a.y + if (a.pose == Pose.SENTADO) 0f else 0.1f) { a.desenha(t) })
        desenhaOrdenado(l)
        if (p != null && !p.cima) {
            // a parede da frente passa por cima de quem está descendo pela portinha
            if (bg != null) t.img(bg, 0, p.y, 0, p.y, Predio.W, Predio.H - p.y)
            folhas(t, p)
        }
        if (fora) {
            // pátio: muda com a hora do dia
            val ceu = luzDe(minuto)
            t.ceu(0, 0, Predio.W, Predio.H, ceu)
            if (ceu.postes > 0f) for (q in luzes) t.luz(q[0] + 1, q[1] - 2, 26, 12, ceu.postes * (.8f + .4f * ceu.escuro))
            // janelas do prédio acesas só se tiver gente dentro
            if (ceu.escuro > 0f) for (j in janelas) t.luz(j[0] + j[2] / 2, j[1] + j[3] + 6, 14, 6, ceu.escuro * .5f * predio.luz)
        } else {
            if (n > 0f) t.noite(0, 0, Predio.W, Predio.H, n * .25f)
            if (predio.luz < 1f) apagado(t, 1f - predio.luz, n)
        }
    }

    /**
     * Luzes apagadas (ninguém na empresa): de dia fica meio escuro (a claridade entra pelas janelas);
     * de noite fica bem escuro.
     */
    private fun apagado(t: Tela, k: Float, noite: Float) {
        val forca = k * (.42f + .46f * noite)
        val px = t.px; val w = t.w
        for (yy in 0 until Predio.H) for (xx in 0 until Predio.W) {
            // de dia, a janela continua clara
            val naJanela = noite < .5f && janelas.any { j -> xx >= j[0] && xx < j[0] + j[2] && yy >= j[1] && yy < j[1] + j[3] }
            val f = 1f - forca * (if (naJanela) .25f else 1f)
            val i = yy * w + xx; val c = px[i]
            px[i] = C.rgb((C.r(c) * f * (1 - .2f * forca)).toInt(), (C.g(c) * f * (1 - .08f * forca)).toInt(), (C.b(c) * f * (1 + .12f * forca)).toInt().coerceAtMost(255))
        }
    }
}
