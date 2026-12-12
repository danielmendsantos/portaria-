package br.app.portaria.nativo.pixel

import android.content.Context

/** Um desenho em pixel: cada letra é um papel de cor (O contorno, S pele, H cabelo...). '.' é vazio. */
class Sprite(val w: Int, val h: Int, val rows: Array<CharArray>) {
    operator fun get(x: Int, y: Int): Char = rows[y][x]
}

/** Lê o arquivo sprites.txt dos assets (o mesmo usado para as prévias). */
object Sprites {
    private val map = HashMap<String, Sprite>()

    fun load(ctx: Context) {
        if (map.isNotEmpty()) return
        ctx.assets.open("sprites.txt").bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
    }

    fun parse(text: String) {
        var name: String? = null
        val cur = ArrayList<String>()
        fun flush() {
            val n = name ?: return
            val w = cur.maxOfOrNull { it.length } ?: 0
            map[n] = Sprite(w, cur.size, Array(cur.size) { i -> cur[i].padEnd(w, '.').toCharArray() })
            cur.clear()
        }
        for (raw in text.lines()) {
            val ln = raw.trimEnd()
            if (ln.startsWith("#") || ln.isBlank()) continue
            if (ln.startsWith("@")) { flush(); name = ln.substring(1).trim().split(" ")[0]; continue }
            cur.add(ln)
        }
        flush()
    }

    operator fun get(name: String): Sprite = map[name] ?: error("sprite $name")
    fun has(name: String) = map.containsKey(name)
}

/** Tela em pixels (ARGB). Tudo é desenhado aqui e depois ampliado sem borrar. */
class PixelCanvas(val w: Int, val h: Int) {
    val px = IntArray(w * h)

    fun clear(c: Int) = px.fill(c)
    fun copyFrom(o: PixelCanvas) = System.arraycopy(o.px, 0, px, 0, px.size)

    fun set(x: Int, y: Int, c: Int) {
        if (x < 0 || y < 0 || x >= w || y >= h) return
        val a = c ushr 24
        if (a == 255) px[y * w + x] = c
        else if (a > 0) px[y * w + x] = mix(px[y * w + x], c or (0xFF shl 24), a / 255f)
    }

    fun get(x: Int, y: Int): Int = if (x < 0 || y < 0 || x >= w || y >= h) 0 else px[y * w + x]

    fun rect(x: Int, y: Int, rw: Int, rh: Int, c: Int) {
        for (j in y until y + rh) for (i in x until x + rw) set(i, j, c)
    }

    /** Escurece um pixel (sombra no chão). */
    fun shade(x: Int, y: Int, f: Float) {
        if (x < 0 || y < 0 || x >= w || y >= h) return
        val c = px[y * w + x]
        px[y * w + x] = rgb((r(c) * f).toInt(), (g(c) * f).toInt(), (b(c) * f).toInt())
    }

    fun blit(s: Sprite, x: Int, y: Int, pal: Map<Char, Int>, flip: Boolean = false, alpha: Float = 1f) {
        for (j in 0 until s.h) for (i in 0 until s.w) {
            val ch = s[if (flip) s.w - 1 - i else i, j]
            if (ch == '.' || ch == ' ') continue
            val c = pal[ch] ?: continue
            if (alpha >= 1f) set(x + i, y + j, c)
            else set(x + i, y + j, (c and 0xFFFFFF) or ((alpha * 255).toInt().coerceIn(0, 255) shl 24))
        }
    }

    companion object {
        fun r(c: Int) = (c shr 16) and 255
        fun g(c: Int) = (c shr 8) and 255
        fun b(c: Int) = c and 255
        fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
        fun mix(c1: Int, c2: Int, t: Float) = rgb(
            (r(c1) + (r(c2) - r(c1)) * t).toInt(), (g(c1) + (g(c2) - g(c1)) * t).toInt(), (b(c1) + (b(c2) - b(c1)) * t).toInt()
        )
        fun hex(s: String): Int {
            val h = s.removePrefix("#")
            return (0xFF shl 24) or h.toInt(16)
        }
    }
}
