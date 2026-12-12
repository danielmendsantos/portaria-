package br.app.portaria.nativo.pixel

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Uma imagem em pixels ARGB (sem pré-multiplicar). */
class Img(val w: Int, val h: Int, val px: IntArray = IntArray(w * h)) {
    fun recorte(x: Int, y: Int, rw: Int, rh: Int): Img {
        val o = Img(rw, rh)
        for (j in 0 until rh) for (i in 0 until rw) {
            val sx = x + i; val sy = y + j
            if (sx in 0 until w && sy in 0 until h) o.px[j * rw + i] = px[sy * w + sx]
        }
        return o
    }

    fun toBitmap(): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
}

/** Lê as imagens e textos que vêm dentro do app (pasta assets). */
object Arte {
    private var am: AssetManager? = null
    private val cache = HashMap<String, Img>()
    private val faltando = HashSet<String>()

    fun init(ctx: Context) { if (am == null) am = ctx.applicationContext.assets }

    fun img(path: String): Img? {
        cache[path]?.let { return it }
        if (path in faltando) return null
        val a = am ?: return null
        val im = try {
            a.open(path).use { s ->
                val o = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
                val b = BitmapFactory.decodeStream(s, null, o) ?: return@use null
                val arr = IntArray(b.width * b.height)
                b.getPixels(arr, 0, b.width, 0, 0, b.width, b.height)
                Img(b.width, b.height, arr)
            }
        } catch (e: Exception) { null }
        if (im == null) faltando.add(path) else cache[path] = im
        return im
    }

    fun texto(path: String): String = try { am?.open(path)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: "" } catch (e: Exception) { "" }
    fun json(path: String): JSONObject = try { JSONObject(texto(path)) } catch (e: Exception) { JSONObject() }
}

object C {
    fun a(c: Int) = c ushr 24
    fun r(c: Int) = (c shr 16) and 255
    fun g(c: Int) = (c shr 8) and 255
    fun b(c: Int) = c and 255
    fun rgb(r: Int, g: Int, b: Int, a: Int = 255) =
        (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun hex(s: String): Int = (0xFF000000 or s.removePrefix("#").toLong(16)).toInt()
    fun mix(c1: Int, c2: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        return rgb((r(c1) + (r(c2) - r(c1)) * u).toInt(), (g(c1) + (g(c2) - g(c1)) * u).toInt(), (b(c1) + (b(c2) - b(c1)) * u).toInt())
    }
    fun perto(c1: Int, c2: Int) = max(abs(r(c1) - r(c2)), max(abs(g(c1) - g(c2)), abs(b(c1) - b(c2))))
}

/** A tela do cenário: tudo é desenhado aqui e depois ampliado sem borrar. */
class Tela(val w: Int, val h: Int) {
    val px = IntArray(w * h)
    // área onde se pode desenhar (recorte)
    var x0 = 0; var y0 = 0; var x1 = w; var y1 = h

    fun recorta(ax: Int, ay: Int, bx: Int, by: Int) { x0 = max(0, ax); y0 = max(0, ay); x1 = min(w, bx); y1 = min(h, by) }
    fun semRecorte() { x0 = 0; y0 = 0; x1 = w; y1 = h }

    fun limpa(c: Int) = px.fill(c)

    fun ponto(x: Int, y: Int, c: Int, alpha: Float = 1f) {
        if (x < x0 || y < y0 || x >= x1 || y >= y1) return
        val a = (C.a(c) * alpha).toInt()
        if (a <= 0) return
        val i = y * w + x
        if (a >= 255) { px[i] = c or (0xFF shl 24); return }
        val o = px[i]; val t = a / 255f
        px[i] = C.rgb(
            (C.r(o) + (C.r(c) - C.r(o)) * t).toInt(), (C.g(o) + (C.g(c) - C.g(o)) * t).toInt(), (C.b(o) + (C.b(c) - C.b(o)) * t).toInt(),
        )
    }

    fun ret(x: Int, y: Int, rw: Int, rh: Int, c: Int, alpha: Float = 1f) {
        for (j in max(y0, y) until min(y1, y + rh)) for (i in max(x0, x) until min(x1, x + rw)) ponto(i, j, c, alpha)
    }

    /** Escurece/azula uma área (noite). n de 0 a 1. */
    fun noite(ax: Int, ay: Int, bx: Int, by: Int, n: Float) {
        if (n <= 0f) return
        val f = 1f - .45f * n
        for (yy in max(0, ay) until min(h, by)) for (xx in max(0, ax) until min(w, bx)) {
            val i = yy * w + xx; val c = px[i]
            px[i] = C.rgb((C.r(c) * f * (1 - .12f * n)).toInt(), (C.g(c) * f * (1 - .02f * n)).toInt(), (C.b(c) * f * (1 + .22f * n)).toInt())
        }
    }

    /** Luz amarelada suave em volta de um ponto (postes à noite). */
    fun luz(cx: Int, cy: Int, rx: Int, ry: Int, forca: Float) {
        if (forca <= 0f) return
        for (j in -ry..ry) for (i in -rx..rx) {
            val d = (i * i).toFloat() / (rx * rx) + (j * j).toFloat() / (ry * ry)
            if (d < 1f) ponto(cx + i, cy + j, 0xFFFFE6A0.toInt(), forca * (1f - d) * .55f)
        }
    }

    /** Copia um pedaço da imagem. flip espelha na horizontal. */
    fun img(im: Img, dx: Int, dy: Int, sx: Int = 0, sy: Int = 0, sw: Int = im.w, sh: Int = im.h, flip: Boolean = false, alpha: Float = 1f) {
        for (j in 0 until sh) {
            val ty = dy + j
            if (ty < y0 || ty >= y1) continue
            val row = (sy + j) * im.w
            for (i in 0 until sw) {
                val tx = dx + i
                if (tx < x0 || tx >= x1) continue
                val c = im.px[row + sx + (if (flip) sw - 1 - i else i)]
                val a = c ushr 24
                if (a == 0) continue
                if (a == 255 && alpha >= 1f) px[ty * w + tx] = c else ponto(tx, ty, c, alpha)
            }
        }
    }

    /** Copia ampliando cada pixel em esc x esc (para os bonecos). */
    fun imgEsc(im: Img, dx: Int, dy: Int, sx: Int, sy: Int, sw: Int, sh: Int, esc: Int, flip: Boolean = false, alpha: Float = 1f) {
        for (j in 0 until sh) {
            val row = (sy + j) * im.w
            for (i in 0 until sw) {
                val c = im.px[row + sx + (if (flip) sw - 1 - i else i)]
                if (c ushr 24 == 0) continue
                val bx = dx + i * esc; val by = dy + j * esc
                for (b in 0 until esc) {
                    val ty = by + b
                    if (ty < y0 || ty >= y1) continue
                    for (a in 0 until esc) {
                        val tx = bx + a
                        if (tx < x0 || tx >= x1) continue
                        if (c ushr 24 == 255 && alpha >= 1f) px[ty * w + tx] = c else ponto(tx, ty, c, alpha)
                    }
                }
            }
        }
    }

    fun elipse(cx: Int, cy: Int, rx: Int, ry: Int, c: Int, alpha: Float = 1f) {
        for (j in -ry..ry) for (i in -rx..rx) {
            val fx = i / (rx + .5f); val fy = j / (ry + .5f)
            if (fx * fx + fy * fy <= 1f) ponto(cx + i, cy + j, c, alpha)
        }
    }

    fun sombra(cx: Int, cy: Int, rx: Int, ry: Int, forca: Float = .28f) = elipse(cx, cy, rx, ry, 0xFF140F28.toInt(), forca)

    fun linha(x0: Int, y0: Int, x1: Int, y1: Int, c: Int, grossura: Int = 1) {
        var x = x0; var y = y0
        val dx = abs(x1 - x0); val dy = -abs(y1 - y0); val sx = if (x0 < x1) 1 else -1; val sy = if (y0 < y1) 1 else -1
        var e = dx + dy
        while (true) {
            if (grossura <= 1) ponto(x, y, c) else ret(x - grossura / 2, y - grossura / 2, grossura, grossura, c)
            if (x == x1 && y == y1) break
            val e2 = 2 * e
            if (e2 >= dy) { e += dy; x += sx }
            if (e2 <= dx) { e += dx; y += sy }
        }
    }
}
