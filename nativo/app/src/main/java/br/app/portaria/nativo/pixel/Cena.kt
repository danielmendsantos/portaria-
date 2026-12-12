package br.app.portaria.nativo.pixel

import android.content.Context
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class Hora {
    DIA, TARDE, NOITE;

    companion object {
        fun de(hora: Int) = when (hora) { in 6..16 -> DIA; 17, 18 -> TARDE; else -> NOITE }
    }
}

/** Uma cena lida do cenas.txt. As coordenadas são da tela lógica de 160x96. */
class Cena(val nome: String, val ops: List<List<String>>) {
    var gente = intArrayOf(20, 140, 50, 74)
    var porta = intArrayOf(80, 50)
    var chegada = intArrayOf(170, 56)
    var saida = intArrayOf(175, 56)

    init {
        for (op in ops) {
            val a = op.drop(1).mapNotNull { it.toIntOrNull() }
            when (op[0]) {
                "gente" -> gente = a.toIntArray()
                "porta" -> porta = a.toIntArray()
                "chegada" -> chegada = a.toIntArray()
                "saida" -> saida = a.toIntArray()
            }
        }
    }
}

object Cenas {
    const val W = 160
    const val H = 96
    private val cores = HashMap<String, Array<Int>>()
    private val cenas = HashMap<String, Cena>()

    fun load(ctx: Context) {
        if (cenas.isNotEmpty()) return
        Sprites.load(ctx)
        ctx.assets.open("cenas.txt").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
    }

    fun parse(text: String) {
        var nome: String? = null
        var ops = ArrayList<List<String>>()
        fun flush() { nome?.let { cenas[it] = Cena(it, ops) }; ops = ArrayList() }
        for (raw in text.lines()) {
            var ln = raw.trim()
            if (ln.isEmpty() || ln.startsWith("#")) continue
            // comentário no fim da linha só depois de um espaço (cores usam #)
            val k = ln.indexOf(" # ")
            if (k > 0) ln = ln.substring(0, k).trim()
            val t = ln.split(Regex("\\s+"))
            when {
                t[0] == "cor" -> cores[t[1]] = arrayOf(PixelCanvas.hex(t[2]), PixelCanvas.hex(t[3]), PixelCanvas.hex(t[4]))
                t[0] == "@cena" -> { flush(); nome = t[1] }
                else -> ops.add(t)
            }
        }
        flush()
    }

    operator fun get(nome: String): Cena = cenas[nome] ?: error("cena $nome")

    fun cor(nome: String, h: Hora): Int =
        if (nome.startsWith("#")) PixelCanvas.hex(nome) else cores[nome]?.get(h.ordinal) ?: 0xFFFF00FF.toInt()

    private val CEU = mapOf(
        Hora.DIA to (PixelCanvas.hex("#8fd3ff") to PixelCanvas.hex("#c9ecff")),
        Hora.TARDE to (PixelCanvas.hex("#f59e6b") to PixelCanvas.hex("#ffd29a")),
        Hora.NOITE to (PixelCanvas.hex("#141b3d") to PixelCanvas.hex("#2a3366")),
    )

    private val PORTEIRO = mapOf(
        'T' to PixelCanvas.hex("#1f2b4d"), 't' to PixelCanvas.hex("#16203a"), 'H' to PixelCanvas.hex("#2b1d16"),
        'h' to PixelCanvas.hex("#1a110c"), 'S' to PixelCanvas.hex("#f0bb8f"), 's' to PixelCanvas.hex("#d0956b"),
        'W' to PixelCanvas.hex("#f2b632"), 'k' to PixelCanvas.hex("#6b4430"),
    )

    /** Desenha a cena inteira num quadro. t = milissegundos (anima TVs, nuvens, porteiro). */
    fun desenha(c: PixelCanvas, cena: Cena, h: Hora, t: Long, gente: List<Andante>) {
        val luzes = ArrayList<IntArray>()
        val sec = t / 1000f
        for (op in cena.ops) {
            val a = op.drop(1)
            fun i(k: Int) = a[k].toInt()
            when (op[0]) {
                "ceu" -> {
                    val (top, bot) = CEU.getValue(h)
                    val x = i(0); val y = i(1); val w = i(2); val hh = i(3)
                    for (j in 0 until hh) {
                        val cc = PixelCanvas.mix(top, bot, j / (hh - 1f).coerceAtLeast(1f))
                        for (k in 0 until w) c.set(x + k, y + j, cc)
                    }
                    if (h == Hora.NOITE) {
                        val r = Random(x * 31 + y)
                        repeat(w * hh / 120) {
                            val sx = x + r.nextInt(w); val sy = y + r.nextInt((hh - 12).coerceAtLeast(1))
                            val brilho = 0.55f + 0.45f * sin(sec * 2f + it).toFloat()
                            c.set(sx, sy, PixelCanvas.mix(top, 0xFFFFFFFF.toInt(), brilho))
                        }
                    }
                }
                "ret" -> c.rect(i(0), i(1), i(2), i(3), cor(a[4], h))
                "spr" -> {
                    val pal = HashMap<Char, Int>()
                    for (m in a.drop(3)) { val p = m.split("="); if (p.size == 2) pal[p[0][0]] = cor(p[1], h) }
                    c.blit(Sprites[a[0]], i(1), i(2), pal)
                }
                "nuvem" -> if (h != Hora.NOITE) {
                    val y = i(0)
                    val span = Cenas.W + 40
                    val x = ((sec * 3f + y * 13f) % span).toInt() - 20
                    c.blit(Sprites["nuvem"], x, y, mapOf('O' to cor("contorno", h), 'W' to 0xFFFFFFFF.toInt()))
                }
                "tela" -> tela(c, i(0), i(1), i(2), i(3), h, sec)
                "porteiro" -> {
                    val bob = if (((sec / 1.6f).toInt()) % 2 == 0) 0 else 1
                    c.blit(Sprites["porteiro_costas"], i(0), i(1) + bob, PORTEIRO + ('O' to cor("contorno", h)))
                }
                "luz" -> luzes.add(intArrayOf(i(0), i(1)))
            }
        }
        for (p in gente.sortedBy { it.y }) p.desenha(c)
        if (h == Hora.NOITE) for (l in luzes) brilho(c, l[0], l[1])
    }

    private fun tela(c: PixelCanvas, x: Int, y: Int, w: Int, hh: Int, h: Hora, sec: Float) {
        val tv = Sprites["tv"]
        c.blit(tv, x, y, mapOf('O' to cor("contorno", h), 'g' to PixelCanvas.hex("#4b4f59"), 'V' to PixelCanvas.hex("#2a5e58"),
            'r' to if (((sec * 2).toInt()) % 2 == 0) PixelCanvas.hex("#e2513b") else PixelCanvas.hex("#4b4f59")))
        val claro = PixelCanvas.hex("#a8f0d8")
        for (k in 0..1) {
            val f = (sin(sec * (0.6f + k * 0.35f) + x * 0.7f + k * 2f) + 1f) / 2f
            val px = x + 3 + (f * (w - 8)).toInt()
            val py = y + 4 + k * 2
            c.set(px, py, claro); c.set(px, py + 1, claro); c.set(px + 1, py + 1, claro)
        }
        var j = y + 2
        while (j < y + hh - 2) {
            for (k in x + 2 until x + w - 2) c.shade(k, j, 0.88f)
            j += 2
        }
    }

    private fun brilho(c: PixelCanvas, lx: Int, ly: Int) {
        for (j in -14 until 30) for (i in -14 until 14) {
            val d = sqrt((i * i + (j * 0.6f) * (j * 0.6f)).toDouble()).toFloat()
            if (d >= 16f) continue
            val x = lx + i; val y = ly + j
            if (x < 0 || y < 0 || x >= c.w || y >= c.h) continue
            val f = 0.35f * (1 - d / 16f)
            val o = c.get(x, y)
            c.px[y * c.w + x] = PixelCanvas.rgb(
                (PixelCanvas.r(o) + (255 - PixelCanvas.r(o)) * f).toInt(),
                (PixelCanvas.g(o) + (230 - PixelCanvas.g(o)) * f).toInt(),
                (PixelCanvas.b(o) + (140 - PixelCanvas.b(o)) * f).toInt(),
            )
        }
    }
}

/** Um bonequinho andando na cena. */
class Andante(val id: String, var avatar: Avatar, var x: Float, var y: Float) {
    enum class Modo { VAGANDO, ENTRANDO, SAINDO, CHEGANDO, INDO_EMBORA }

    var modo = Modo.VAGANDO
    var tx = x
    var ty = y
    var espera = 0f
    var fase = 0f
    var alpha = 1f
    var fim = false
    var andando = false
    var vel = 13f

    fun vai(x: Float, y: Float, m: Modo = modo) { tx = x; ty = y; modo = m; espera = 0f }

    fun passo(dt: Float, cena: Cena, r: Random) {
        if (fim) return
        if (modo == Modo.ENTRANDO || modo == Modo.SAINDO) {
            if (perto()) { alpha -= dt * 2.2f; andando = false; if (alpha <= 0f) fim = true; return }
        }
        if (espera > 0f) { espera -= dt; andando = false; return }
        val dx = tx - x; val dy = ty - y
        val d = sqrt(dx * dx + dy * dy)
        val v = if (modo == Modo.VAGANDO) vel else vel * 1.7f
        if (d < 0.6f) {
            andando = false
            when (modo) {
                Modo.VAGANDO -> { espera = 0.8f + r.nextFloat() * 3.5f; alvo(cena, r) }
                Modo.CHEGANDO -> { modo = Modo.VAGANDO; espera = 0.6f + r.nextFloat(); alvo(cena, r) }
                Modo.INDO_EMBORA -> fim = true
                else -> {}
            }
            return
        }
        andando = true
        fase += dt
        val s = (v * dt).coerceAtMost(d)
        x += dx / d * s; y += dy / d * s
    }

    private fun perto() = abs(tx - x) < 0.8f && abs(ty - y) < 0.8f

    fun alvo(cena: Cena, r: Random) {
        val g = cena.gente
        tx = (g[0] + r.nextInt((g[1] - g[0] - 12).coerceAtLeast(1))).toFloat()
        ty = (g[2] + r.nextInt((g[3] - g[2] + 1).coerceAtLeast(1))).toFloat()
    }

    fun desenha(c: PixelCanvas) {
        val p = if (!andando) 0 else if (((fase * 7f).toInt()) % 2 == 0) 1 else 2
        Boneco.desenha(c, avatar, x.toInt(), y.toInt(), p, alpha = alpha.coerceIn(0f, 1f), sombra = alpha > 0.5f)
    }
}
