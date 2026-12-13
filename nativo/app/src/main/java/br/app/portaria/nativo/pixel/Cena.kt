package br.app.portaria.nativo.pixel

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.hypot

/** Uma cena animada desenhada em pixels. */
interface Cena {
    val w: Int
    val h: Int
    fun passo(dt: Float)
    fun desenha(t: Tela, minuto: Int)
}

fun minutoAgora(): Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

/** 0 de dia, 1 de noite, com entardecer e amanhecer. */
fun noiteDe(minuto: Int): Float = when (minuto) {
    in 0 until 330 -> 1f
    in 330 until 420 -> 1f - (minuto - 330) / 90f
    in 1080 until 1170 -> (minuto - 1080) / 90f
    in 1170..1440 -> 1f
    else -> 0f
}

/** Ponteiros de um relógio de parede. */
fun Tela.relogio(cx: Int, cy: Int, r: Int, minuto: Int) {
    val h = (minuto / 60) % 12; val m = minuto % 60
    val ah = Math.toRadians((h * 30 + m * .5) - 90.0); val am = Math.toRadians(m * 6.0 - 90.0)
    linha(cx, cy, cx + (Math.cos(ah) * (r - 2)).toInt(), cy + (Math.sin(ah) * (r - 2)).toInt(), 0xFF2B2D35.toInt())
    linha(cx, cy, cx + (Math.cos(am) * r).toInt(), cy + (Math.sin(am) * r).toInt(), 0xFFC83030.toInt())
}

enum class Pose { EM_PE, ANDANDO, SENTADO, APERTANDO }

/** Um passo do roteiro de um personagem. */
sealed class Passo
/** Anda até (x, y). Com [re], vai de ré: continua virado para o mesmo lado. */
class Vai(val x: Float, val y: Float, val vel: Float = 0f, val re: Boolean = false) : Passo()
class Pausa(var s: Float) : Passo()
class Ate(val ok: (Ator) -> Boolean) : Passo()
class Faz(val f: (Ator) -> Unit) : Passo()
class Fade(val para: Float, val vel: Float = 2.5f) : Passo()
class Vira(val dir: Int) : Passo()

/**
 * Pessoa ou carro em cena. Segue um roteiro (fila de passos); quando a fila acaba,
 * a cena decide o que ele faz a seguir.
 */
class Ator(val id: String, var av: Avatar?, var x: Float, var y: Float) {
    var carro: String? = null      // cor do carro, quando é um carro
    var garupa: Avatar? = null     // quem vai na garupa, quando é uma moto
    var papel = ""
    var dir = 2                    // 0 cima, 1 esquerda, 2 baixo, 3 direita
    var pose = Pose.EM_PE
    var t = 0f
    var andou = 0f
    var alpha = 1f
    var vel = 30f
    var fim = false
    var timer = 0f
    var spot = -1
    var dados = 0
    val fila = ArrayDeque<Passo>()
    val livre get() = fila.isEmpty()
    /** Diz se o próximo passo (para nx, ny) bateria em alguém; aí o ator espera parado. */
    var bloqueio: ((Ator, Float, Float) -> Any?)? = null
    /** Com quem está esperando (para não bater), ou null. */
    var esperandoPor: Any? = null
    var tempoEsperando = 0f
    private var ultimoBloqueio: Any? = null

    fun roteiro(vararg p: Passo) { fila.addAll(p) }

    private fun anda(tx: Float, ty: Float, v: Float, dt: Float, re: Boolean = false): Boolean {
        val dx = tx - x; val dy = ty - y
        val d = hypot(dx, dy)
        if (d < 0.6f) { x = tx; y = ty; return true }
        val s = minOf(d, v * dt)
        val b = bloqueio?.invoke(this, x + dx / d * s, y + dy / d * s)
        if (b != null) {
            if (b !== ultimoBloqueio) tempoEsperando = 0f
            esperandoPor = b; tempoEsperando += dt
            if (!re && carro == null) dir = if (abs(dx) > abs(dy)) (if (dx > 0) 3 else 1) else (if (dy > 0) 2 else 0)
            return false
        }
        tempoEsperando = 0f
        x += dx / d * s; y += dy / d * s; andou += s
        if (!re && (abs(dx) > .3f || abs(dy) > .3f)) dir = if (abs(dx) > abs(dy) * (if (carro != null) .6f else 1f)) (if (dx > 0) 3 else 1) else (if (dy > 0) 2 else 0)
        return d - s < 0.6f
    }

    fun passo(dt: Float) {
        t += dt
        ultimoBloqueio = esperandoPor; esperandoPor = null
        var n = 0
        while (fila.isNotEmpty() && n++ < 10) {
            when (val p = fila.first()) {
                is Vai -> {
                    pose = Pose.ANDANDO
                    if (anda(p.x, p.y, if (p.vel > 0f) p.vel else vel, dt, p.re)) { fila.removeFirst(); pose = Pose.EM_PE; continue }
                    if (esperandoPor != null) pose = Pose.EM_PE
                    return
                }
                is Pausa -> { p.s -= dt; if (p.s <= 0f) { fila.removeFirst(); continue }; return }
                is Ate -> { if (p.ok(this)) { fila.removeFirst(); continue }; return }
                is Faz -> { fila.removeFirst(); p.f(this); continue }
                is Fade -> {
                    alpha += if (p.para > alpha) p.vel * dt else -p.vel * dt
                    if ((p.para >= 1f && alpha >= 1f) || (p.para <= 0f && alpha <= 0f) || abs(alpha - p.para) < .02f) {
                        alpha = p.para.coerceIn(0f, 1f); fila.removeFirst(); continue
                    }
                    alpha = alpha.coerceIn(0f, 1f)
                    return
                }
                is Vira -> { dir = p.dir; fila.removeFirst(); continue }
            }
        }
    }

    /** Desenha a pessoa (ou o carro) com os pés em (x, y) + deslocamento. */
    fun desenha(t: Tela, dx: Int = 0, dy: Int = 0) {
        if (alpha <= 0.01f) return
        val px = x.toInt() + dx; val py = y.toInt() + dy
        val c = carro
        if (c != null) { Carros.desenha(t, c, dir, px, py, alpha, piloto = av, garupa = garupa); return }
        val a = av ?: return
        when (pose) {
            Pose.ANDANDO -> Boneco.desenha(t, a, Anim.ANDA, dir, 1 + ((andou / 3.6f).toInt() % 8), px, py, alpha)
            Pose.SENTADO -> Boneco.desenha(t, a, Anim.SENTA, dir, 2, px, py + 6, alpha, sombra = false)
            // trabalhando (consertando, mexendo na prateleira): mexe os braços com umas paradinhas
            Pose.APERTANDO -> {
                val k = ((this.t * 7f + (id.hashCode() and 7)).toInt()) % 14
                Boneco.desenha(t, a, Anim.APERTA, dir, if (k < 8) k else 0, px, py, alpha)
            }
            else -> Boneco.desenha(t, a, Anim.PARADO, dir, ((this.t * 1.4f + id.hashCode() % 7).toInt() % 2), px, py, alpha)
        }
    }
}

/** Carros em pixel art (de trás, de frente e de lado), em várias cores. */
object Carros {
    val CORES = listOf("prata", "branco", "preto", "vermelho", "azul", "verde", "amarelo")

    /** Converte a cor escrita no cadastro ("Prata", "branco"...) numa das cores desenhadas. */
    fun cor(texto: String?, id: String = ""): String {
        val s = (texto ?: "").lowercase()
        return when {
            "pret" in s -> "preto"; "bran" in s -> "branco"; "prat" in s || "cinz" in s || "chumb" in s || "grafi" in s -> "prata"
            "verm" in s || "vinho" in s || "bord" in s -> "vermelho"; "azul" in s -> "azul"; "verd" in s -> "verde"
            "amar" in s || "dourad" in s || "laranj" in s -> "amarelo"
            else -> CORES[Math.floorMod(id.hashCode(), CORES.size)]
        }
    }

    /** Cor de moto vem como "moto:vermelho". */
    fun moto(cor: String) = cor.startsWith("moto:")

    /** Desenha o carro (ou a moto, com o [piloto] sentado nela). */
    fun desenha(t: Tela, cor: String, dir: Int, x: Int, y: Int, alpha: Float = 1f, piloto: Avatar? = null, garupa: Avatar? = null) {
        if (moto(cor)) { desenhaMoto(t, cor.removePrefix("moto:"), dir, x, y, alpha, piloto, garupa); return }
        when (dir) {
            0 -> Arte.img("cena/carros/${cor}_costas.png")?.let { t.img(it, x - it.w / 2, y - it.h + 2, alpha = alpha) }
            2 -> Arte.img("cena/carros/${cor}_frente.png")?.let { t.img(it, x - it.w / 2, y - it.h + 2, alpha = alpha) }
            else -> Arte.img("cena/carros/${cor}_lado.png")?.let { t.img(it, x - it.w / 2, y - it.h + 3, flip = dir == 1, alpha = alpha) }
        }
    }

    private fun desenhaMoto(t: Tela, cor: String, dir: Int, x: Int, y: Int, alpha: Float, piloto: Avatar?, garupa: Avatar? = null) {
        val vista = when (dir) { 0 -> "costas"; 2 -> "frente"; else -> "lado" }
        val im = Arte.img("cena/motos/${cor}_$vista.png") ?: return
        val ix = x - im.w / 2; val iy = y - im.h + 2
        t.sombra(x, y + 1, im.w / 2, 2)
        t.img(im, ix, iy, flip = dir == 1, alpha = alpha)
        // a garupa senta atrás do piloto (de costas, fica na frente dele)
        val (gx, gy) = when (dir) { 0 -> 0 to -9; 2 -> 0 to -17; 1 -> 27 to -12; else -> -27 to -12 }
        if (garupa != null && dir != 0) Boneco.desenha(t, garupa, Anim.SENTA, dir, 2, x + gx, y + 2 + gy, alpha, sombra = false)
        if (piloto != null) {
            val (dx, dy) = when (dir) { 0 -> 0 to -12; 2 -> 0 to -14; 1 -> 17 to -12; else -> -17 to -12 }
            Boneco.desenha(t, piloto, Anim.SENTA, dir, 2, x + dx, y + 2 + dy, alpha, sombra = false)
            // de lado: braço esticado segurando o guidão
            if (dir == 1 || dir == 3) Boneco.desenhaParte(t, piloto, Anim.APERTA, dir, 5, x + dx, y + 2 + dy, 44, 2, alpha)
            if (garupa != null && dir == 0) Boneco.desenha(t, garupa, Anim.SENTA, dir, 2, x + gx, y + 2 + gy, alpha, sombra = false)
            // de frente, o guidão fica na frente das mãos
            if (dir == 2) t.img(im, ix, iy + 8, 0, 8, im.w, 5, alpha = alpha)
        }
    }
}

/** Algo para desenhar em ordem de profundidade (quem está mais embaixo fica na frente). */
class Item(val y: Float, val f: () -> Unit)

fun desenhaOrdenado(l: MutableList<Item>) { l.sortBy { it.y }; for (i in l) i.f() }
