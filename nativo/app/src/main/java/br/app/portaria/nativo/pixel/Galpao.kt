package br.app.portaria.nativo.pixel

import kotlin.math.max
import kotlin.random.Random

/** Uma cena com nomes em cima das pessoas, que se pode tocar. */
interface Palco : Cena {
    fun ajusta(novoH: Int)
    fun rotulos(): List<Rotulo>
    fun quem(x: Float, y: Float): String?
}

/** Quem está lá dentro. */
data class DentroG(val id: String, val nome: String, val av: Avatar, val veiculo: String? = null)

/**
 * O galpão da empresa (aba Entrada): quem já entrou fica aqui,
 * tomando café, sentado na mesa, olhando as máquinas e andando à toa.
 */
class Galpao(semente: Int = 11) : Palco {
    override val w = 97
    override var h = 190
        private set

    private class Lugar(val tipo: String, val x: Float, val y: Float, val dir: Int) { var dono: String? = null }
    private class Prop(val img: String, val x: Int, val y: Int) { val base get() = y + (Arte.img(img)?.h ?: 0) }

    private val rnd = Random(semente)
    private val gente = LinkedHashMap<String, Ator>()
    private val dados = HashMap<String, DentroG>()
    private val saindo = HashSet<String>()
    private val lugares = mutableListOf<Lugar>()
    private val props = mutableListOf<Prop>()
    private var t = 0f
    private val PORTA_X = -10f
    private val PORTA_Y = 64f

    init { monta() }

    override fun ajusta(novoH: Int) {
        val n = max(150, novoH)
        if (n != h) { h = n; monta(); for (a in gente.values) { a.fila.clear(); a.spot = -1; a.timer = 0f } }
    }

    private fun monta() {
        val donos = lugares.associate { it.tipo + it.x + it.y to it.dono }
        lugares.clear(); props.clear()
        val chao = h - 48f
        val mesaY = (48 + chao * .30f).toInt()
        val bancoY = mesaY + 15
        val gerY = (48 + chao * .62f).toInt()
        val caiY = (48 + chao * .66f).toInt()
        props += Prop("portao/mesa.png", 14, mesaY)
        props += Prop("portao/banco.png", 14, bancoY)
        props += Prop("portao/gerador.png", 6, gerY)
        props += Prop("portao/caixas.png", 60, caiY)
        props += Prop("portao/vaso.png", 84, 60)
        // sentados atrás da mesa (a mesa esconde as pernas) e no banco (de costas)
        for (x in listOf(22f, 30f, 38f, 46f)) lugares += Lugar("mesa", x, mesaY + 5f, 2)
        for (x in listOf(24f, 40f)) lugares += Lugar("banco", x, bancoY + 3f, 0)
        lugares += Lugar("cafe", 44f, 55f, 0); lugares += Lugar("cafe", 52f, 56f, 0)
        lugares += Lugar("agua", 66f, 55f, 0)
        lugares += Lugar("prateleira", 10f, 55f, 0); lugares += Lugar("prateleira", 22f, 56f, 0)
        lugares += Lugar("maquina", 80f, 58f, 0)
        lugares += Lugar("maquina", 20f, gerY + 27f, 0)
        lugares += Lugar("caixas", 76f, caiY + 27f, 0)
        for (i in 0 until 8) lugares += Lugar("passeio", 8f + rnd.nextFloat() * 80f, 66f + rnd.nextFloat() * (h - 74f), rnd.nextInt(4))
        for (l in lugares) l.dono = donos[l.tipo + l.x + l.y]
    }

    fun sync(lista: List<DentroG>) {
        val ids = lista.map { it.id }.toSet()
        val primeira = gente.isEmpty()
        for (d in lista) {
            dados[d.id] = d
            if (d.id !in gente) {
                val a = Ator(d.id, d.av, PORTA_X, PORTA_Y).apply { vel = 16f }
                if (primeira) {
                    // ao abrir o app, todo mundo já está em algum lugar
                    val l = livre()
                    if (l != null) { l.dono = a.id; a.spot = lugares.indexOf(l); a.x = l.x; a.y = l.y; a.dir = l.dir; a.timer = 2f + rnd.nextFloat() * 8f }
                    else { a.x = 10f + rnd.nextFloat() * 77f; a.y = 70f + rnd.nextFloat() * (h - 80f) }
                } else a.roteiro(Vai(8f, PORTA_Y))
                gente[d.id] = a
            }
            saindo -= d.id
        }
        for (id in gente.keys.toList()) if (id !in ids && id !in saindo) {
            // foi embora: anda até a porta e some
            val a = gente[id] ?: continue
            saindo += id
            lugares.filter { it.dono == id }.forEach { it.dono = null }
            a.fila.clear(); a.roteiro(Vai(8f, PORTA_Y), Vai(PORTA_X, PORTA_Y), Fade(0f, 4f), Faz { gente.remove(id); saindo -= id })
        }
    }

    private fun livre(tipo: String? = null): Lugar? {
        val l = lugares.filter { it.dono == null && (tipo == null || it.tipo == tipo) }
        return if (l.isEmpty()) null else l[rnd.nextInt(l.size)]
    }

    private fun escolhe(a: Ator) {
        lugares.filter { it.dono == a.id }.forEach { it.dono = null }
        val tipo = when (rnd.nextInt(10)) { 0, 1, 2 -> "mesa"; 3 -> "banco"; 4 -> "cafe"; 5 -> "agua"; 6 -> "maquina"; 7 -> "prateleira"; 8 -> "caixas"; else -> "passeio" }
        val l = livre(tipo) ?: livre() ?: return
        l.dono = a.id
        a.spot = lugares.indexOf(l)
        // anda primeiro na horizontal por um corredor e depois vai até o lugar
        val corredor = if (rnd.nextBoolean()) 62f else (h - 12f).coerceAtLeast(70f)
        if (kotlin.math.abs(a.y - l.y) > 10f && rnd.nextBoolean()) a.roteiro(Vai(a.x, corredor), Vai(l.x, corredor))
        a.roteiro(Vai(l.x, l.y), Vira(l.dir))
        a.timer = when (l.tipo) { "mesa", "banco" -> 10f + rnd.nextFloat() * 14f; "passeio" -> 2f + rnd.nextFloat() * 4f; else -> 4f + rnd.nextFloat() * 7f }
    }

    override fun passo(dt: Float) {
        t += dt
        for (a in gente.values.toList()) {
            a.passo(dt)
            if (a.id in saindo || !a.livre) continue
            a.timer -= dt
            if (a.timer <= 0f) escolhe(a)
            else if (lugares.getOrNull(a.spot)?.tipo == "passeio" && rnd.nextFloat() < dt * .2f) a.dir = rnd.nextInt(4)
        }
    }

    override fun rotulos(): List<Rotulo> = gente.values.filter { it.alpha > .6f && it.x > -4 && it.id !in saindo }.map { a ->
        val d = dados[a.id]
        val sentado = lugares.getOrNull(a.spot)?.let { (it.tipo == "mesa" || it.tipo == "banco") && a.livre && it.dono == a.id } == true
        Rotulo(a.id, d?.nome ?: "", a.x, a.y - Mini.H + (if (sentado && lugares[a.spot].tipo == "banco") 3 else 0), d?.veiculo)
    }

    override fun quem(x: Float, y: Float): String? =
        gente.values.filter { it.alpha > .6f && it.id !in saindo }.sortedByDescending { it.y }.firstOrNull { a ->
            x >= a.x - 8f && x <= a.x + 8f && y >= a.y - Mini.H - 7f && y <= a.y + 2f
        }?.id

    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        Arte.img("portao/galpao_fundo.png")?.let { t.img(it, 0, 0) }
        val chao = Arte.img("portao/chao.png")
        if (chao != null) {
            var y = 60; var vira = true
            while (y < h) {
                for (j in 0 until chao.h) {
                    val yy = y + j; if (yy >= h) break
                    val sj = if (vira) chao.h - 1 - j else j
                    for (i in 0 until minOf(w, chao.w)) t.px[yy * t.w + i] = chao.px[sj * chao.w + i] or (0xFF shl 24)
                }
                y += chao.h; vira = !vira
            }
        }
        // faixa amarela de segurança
        val am = 0xFFB8963A.toInt()
        for (x in 0 until w step 6) t.ret(x, 61, 3, 1, am)
        val itens = mutableListOf<Item>()
        for (p in props) itens += Item(p.base.toFloat()) { Arte.img(p.img)?.let { t.img(it, p.x, p.y) } }
        for (a in gente.values) itens += Item(a.y) { pessoa(t, a) }
        desenhaOrdenado(itens)
        t.noite(0, 0, w, h, noiteDe(minuto) * .5f)
    }

    private fun pessoa(t: Tela, a: Ator) {
        val av = a.av ?: return
        if (a.alpha <= .01f) return
        val andando = a.pose == Pose.ANDANDO
        val q = if (andando) 1 + ((a.andou / 2.2f).toInt() % 2) else 0
        val lado = a.dir == 1 || a.dir == 3
        val im = Mini.img(av, q, a.dir == 0, lado)
        val sentado = !andando && lugares.getOrNull(a.spot)?.let { it.dono == a.id && (it.tipo == "mesa" || it.tipo == "banco") && kotlin.math.abs(a.x - it.x) < 1f && kotlin.math.abs(a.y - it.y) < 1f } == true
        if (!sentado) t.sombra(a.x.toInt(), a.y.toInt(), 5, 1, .3f * a.alpha)
        val bob = if (andando && q == 1) 1 else if (!andando && !sentado && ((this.t + a.id.hashCode() % 5) % 3f) < .2f) 1 else 0
        t.img(im, a.x.toInt() - Mini.W / 2, a.y.toInt() - Mini.H + 1 - bob + (if (sentado) 2 else 0), flip = a.dir == 3, alpha = a.alpha)
    }
}
