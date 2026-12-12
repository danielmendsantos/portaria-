package br.app.portaria.nativo.pixel

import org.json.JSONArray
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Quem está dentro da empresa. */
class Dentro(val id: String, val av: Avatar, val visitante: Boolean)

/**
 * Tela de entrada: o escritório por dentro. Cada pessoa escolhe sozinha o que fazer
 * (sentar na mesa, no sofá, no banco, beber água, tomar café, olhar a janela, ir ao banheiro...)
 * e anda até lá desviando dos móveis.
 */
class Escritorio : Cena {
    companion object {
        const val W = 360
        const val H = 264
        private const val CEL = 6
        private const val GW = W / CEL
        private const val GH = H / CEL
    }

    override val w = W
    override val h = H

    private class Spot(val tipo: String, val x: Float, val y: Float, val dir: Int) { var dono: String? = null }
    private class Prop(val img: String, val x: Int, val y: Int, val base: Float)

    private val r = Random(21)
    private var tempo = 0f
    private var iniciado = false
    private val gente = ArrayList<Ator>()
    private val visitante = HashMap<String, Boolean>()

    private val info by lazy { Arte.json("cena/escritorio.json") }
    private val spots: List<Spot> by lazy {
        val a = info.optJSONArray("spots") ?: JSONArray()
        (0 until a.length()).map { val o = a.getJSONObject(it); Spot(o.getString("t"), o.getDouble("x").toFloat(), o.getDouble("y").toFloat(), o.optInt("d", 2)) }
    }
    private val props: List<Prop> by lazy {
        val a = info.optJSONArray("props") ?: JSONArray()
        (0 until a.length()).map { val o = a.getJSONObject(it); Prop(o.getString("img"), o.getInt("x"), o.getInt("y"), o.getDouble("base").toFloat()) }
    }
    private fun lista(k: String): List<IntArray> {
        val a = info.optJSONArray(k) ?: return emptyList()
        return (0 until a.length()).map { i -> val q = a.getJSONArray(i); IntArray(q.length()) { q.getInt(it) } }
    }
    private val janelas by lazy { lista("janelas") }
    private fun par(k: String, x: Int, y: Int): IntArray = info.optJSONArray(k)?.let { a -> intArrayOf(a.optInt(0, x), a.optInt(1, y)) } ?: intArrayOf(x, y)
    private val entrada by lazy { par("entrada", 21, 62) }
    private val relogio by lazy { par("relogio", 214, 18) }

    // ---------- mapa para andar sem atravessar os móveis ----------
    private val bloq: BooleanArray by lazy {
        val b = BooleanArray(GW * GH)
        val rs = lista("bloq")
        for (j in 0 until GH) for (i in 0 until GW) {
            val cx = i * CEL + CEL / 2; val cy = j * CEL + CEL / 2
            b[j * GW + i] = cy < 62 || cy > H - 4 || cx < 4 || cx > W - 4 ||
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
        // tira pontos desnecessários (anda reto quando dá)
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
    private fun aproximacao(s: Spot) = if (s.tipo == "mesa") s.x to s.y - 9f else s.x to s.y

    private fun escolhe(a: Ator): Spot? {
        val vis = visitante[a.id] == true
        val pesos = if (vis) mapOf("sofa" to 30, "banco" to 18, "agua" to 10, "cafe" to 12, "passeio" to 14, "janela" to 8, "quadro" to 4, "banheiro" to 4)
        else mapOf("mesa" to 48, "cafe" to 10, "agua" to 9, "passeio" to 8, "janela" to 5, "quadro" to 5, "impressora" to 6, "banheiro" to 4, "sofa" to 5)
        repeat(4) {
            var k = r.nextInt(pesos.values.sum())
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
        "sofa" -> 10f + r.nextFloat() * 25f
        "banco" -> 8f + r.nextFloat() * 18f
        "banheiro" -> 8f + r.nextFloat() * 12f
        "passeio" -> 1f + r.nextFloat() * 3f
        else -> 3f + r.nextFloat() * 6f
    }

    private fun senta(s: Spot) = s.tipo == "mesa" || s.tipo == "sofa" || s.tipo == "banco"

    /** Monta o roteiro: andar até o lugar, ficar lá um tempo e liberar. */
    private fun planeja(a: Ator) {
        val s = escolhe(a) ?: return a.roteiro(Pausa(2f + r.nextFloat() * 3f))
        s.dono = a.id
        a.spot = spots.indexOf(s)
        val (ax, ay) = aproximacao(s)
        for ((x, y) in caminho(a.x, a.y, ax, ay)) a.roteiro(Vai(x, y))
        if (ax != s.x || ay != s.y) a.roteiro(Vai(s.x, s.y, 14f))
        fica(a, s, duracao(s.tipo))
    }

    private fun fica(a: Ator, s: Spot, tempo: Float) {
        val (ax, ay) = aproximacao(s)
        when {
            senta(s) -> a.roteiro(
                Faz { it.pose = Pose.SENTADO; it.dir = s.dir }, Pausa(tempo),
                Faz { it.pose = Pose.EM_PE }, Vai(ax, ay + if (s.tipo == "mesa") 0f else 6f, 14f), Faz { s.dono = null; it.spot = -1 },
            )
            s.tipo == "banheiro" -> a.roteiro(
                Vira(0), Fade(0f, 3f), Pausa(tempo), Fade(1f, 3f), Vai(s.x, s.y + 10f, 20f), Faz { s.dono = null; it.spot = -1 },
            )
            s.tipo == "passeio" -> a.roteiro(
                Vira(r.nextInt(4)), Pausa(tempo / 2), Vira(r.nextInt(4)), Pausa(tempo / 2), Faz { s.dono = null; it.spot = -1 },
            )
            else -> a.roteiro(Vira(s.dir), Pausa(tempo), Faz { s.dono = null; it.spot = -1 })
        }
    }

    /** Atualiza quem está dentro: quem chegou entra pela porta, quem saiu vai embora pela porta. */
    fun sync(lista: List<Dentro>) {
        val ids = lista.map { it.id }.toSet()
        for (a in gente) if (a.id !in ids && a.papel != "saindo") vaiEmbora(a)
        for (d in lista) {
            visitante[d.id] = d.visitante
            val ja = gente.firstOrNull { it.id == d.id && it.papel != "saindo" }
            if (ja != null) { ja.av = d.av; continue }
            gente.removeAll { it.id == d.id }
            if (!iniciado) {
                // já começa no meio de alguma coisa
                val a = Ator(d.id, d.av, 0f, 0f).apply { vel = 24f + r.nextFloat() * 8f }
                val s = escolhe(a)
                if (s == null) { val p = spots.filter { it.tipo == "passeio" }.random(r); a.x = p.x; a.y = p.y }
                else { s.dono = a.id; a.spot = spots.indexOf(s); a.x = s.x; a.y = s.y; fica(a, s, r.nextFloat() * duracao(s.tipo)) }
                gente.add(a)
            } else {
                val a = Ator(d.id, d.av, entrada[0].toFloat(), entrada[1].toFloat()).apply {
                    vel = 24f + r.nextFloat() * 8f; alpha = 0f; dir = 2; papel = "chegando"
                }
                a.roteiro(Fade(1f, 2.5f), Vai(entrada[0].toFloat(), entrada[1] + 16f), Faz { it.papel = "" })
                gente.add(a)
            }
        }
        iniciado = true
    }

    private fun vaiEmbora(a: Ator) {
        a.fila.clear()
        if (a.spot in spots.indices) {
            val s = spots[a.spot]; s.dono = null
            if (a.pose == Pose.SENTADO) { val (ax, ay) = aproximacao(s); a.pose = Pose.EM_PE; a.roteiro(Vai(ax, ay + if (s.tipo == "mesa") 0f else 6f, 16f)) }
            if (s.tipo == "banheiro" && a.alpha < 1f) a.roteiro(Fade(1f, 3f), Vai(s.x, s.y + 10f, 20f))
        }
        a.spot = -1; a.papel = "saindo"; a.vel = 34f
        val (sx, sy) = a.fila.lastOrNull()?.let { (it as? Vai)?.let { v -> v.x to v.y } } ?: (a.x to a.y)
        for ((x, y) in caminho(sx, sy, entrada[0].toFloat(), entrada[1] + 10f)) a.roteiro(Vai(x, y))
        a.roteiro(Vai(entrada[0].toFloat(), entrada[1].toFloat()), Vira(0), Fade(0f, 2.5f), Faz { it.fim = true })
    }

    override fun passo(dt: Float) {
        tempo += dt
        for (a in gente) {
            a.passo(dt)
            if (a.livre && !a.fim && a.papel != "saindo") planeja(a)
        }
        gente.removeAll { it.fim }
    }

    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        Arte.img("cena/escritorio.png")?.let { t.img(it, 0, 0) } ?: t.limpa(0xFFEDE6D8.toInt())
        val n = noiteDe(minuto)
        // janelas: céu da hora
        for (j in janelas) {
            if (n > 0f) {
                t.ret(j[0], j[1], j[2], j[3], 0xFF1A2448.toInt(), n * .9f)
                for (k in 0 until 6) { val sx = j[0] + (k * 37 + j[1] * 7) % j[2]; val sy = j[1] + (k * 13) % (j[3] / 2); t.ponto(sx, sy, 0xFFFFFFFF.toInt(), n) }
            } else if (minuto in 1020..1100 || minuto in 330..420) t.ret(j[0], j[1], j[2], j[3] - 7, 0xFFFF9A50.toInt(), .3f)
        }
        t.relogio(relogio[0], relogio[1], 5, minuto)
        val l = ArrayList<Item>()
        for (p in props) Arte.img("cena/esc/${p.img}.png")?.let { im -> l.add(Item(p.base) { t.img(im, p.x, p.y) }) }
        for (a in gente) l.add(Item(a.y + if (a.pose == Pose.SENTADO) 0f else 0.1f) { a.desenha(t) })
        desenhaOrdenado(l)
        if (n > 0f) t.noite(0, 0, W, H, n * .25f)
    }
}
