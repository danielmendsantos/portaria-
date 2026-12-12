package br.app.portaria.nativo.pixel

import kotlin.random.Random

/** Como o bonequinho de uma pessoa é montado. */
data class Avatar(
    val fem: Boolean = false,
    val pele: Int = 1,
    val cabelo: String = "cabelo_curto",
    val corCabelo: Int = 0,
    val roupa: Int = 0,
    val saia: Boolean = false,
) {
    companion object {
        val PELES = listOf(
            "#ffd9b8" to "#e8b08c", "#f0bb8f" to "#d0956b", "#c98a5e" to "#a66b44",
            "#8d5a3b" to "#6e4129", "#5e3a26" to "#452819",
        )
        val CORES_CABELO = listOf(
            "#2b1d16" to "#1a110c", "#6b3e1f" to "#4d2b14", "#d9a441" to "#b07f26",
            "#b5482a" to "#8a331c", "#9aa0a8" to "#737980", "#1d1d2b" to "#11111a",
        )
        val ROUPAS = listOf(
            "#3b5bfd" to "#2a43c4", "#e2513b" to "#b33a28", "#2fb36b" to "#21844e", "#f2b632" to "#c48d1d",
            "#8e5bd9" to "#6b40ab", "#ffffff" to "#d3d7e0", "#ff7eb6" to "#d65a92", "#3a3f4a" to "#262a33",
        )
        val CABELOS_M = listOf("cabelo_curto", "cabelo_espetado", "cabelo_raspado", "bone")
        val CABELOS_F = listOf("cabelo_longo", "cabelo_rabo", "cabelo_chanel", "cabelo_coque")
        val TODOS_CABELOS = CABELOS_M + CABELOS_F
        val NOME_CABELO = mapOf(
            "cabelo_curto" to "Curto", "cabelo_espetado" to "Espetado", "cabelo_raspado" to "Raspado", "bone" to "Boné",
            "cabelo_longo" to "Longo", "cabelo_rabo" to "Rabo de cavalo", "cabelo_chanel" to "Chanel", "cabelo_coque" to "Coque",
        )

        fun aleatorio(fem: Boolean, r: Random = Random.Default) = Avatar(
            fem = fem,
            pele = r.nextInt(PELES.size),
            cabelo = (if (fem) CABELOS_F else CABELOS_M).random(r),
            corCabelo = r.nextInt(CORES_CABELO.size),
            roupa = r.nextInt(ROUPAS.size),
            saia = fem && r.nextBoolean(),
        )

        /** Sempre o mesmo bonequinho para o mesmo nome (para quem ainda não tem um). */
        fun doNome(nome: String, fem: Boolean) = aleatorio(fem, Random(nome.lowercase().hashCode()))
    }
}

object Boneco {
    val CONTORNO = PixelCanvas.hex("#22182a")
    private val cache = HashMap<Avatar, Map<Char, Int>>()

    fun paleta(a: Avatar): Map<Char, Int> = cache.getOrPut(a) {
        val (sk, ss) = Avatar.PELES[a.pele.coerceIn(0, Avatar.PELES.size - 1)]
        val (hc, hs) = Avatar.CORES_CABELO[a.corCabelo.coerceIn(0, Avatar.CORES_CABELO.size - 1)]
        val (sh, st) = Avatar.ROUPAS[a.roupa.coerceIn(0, Avatar.ROUPAS.size - 1)]
        val h: (String) -> Int = { PixelCanvas.hex(it) }
        mapOf(
            'O' to CONTORNO, 'S' to h(sk), 's' to h(ss), 'E' to CONTORNO, 'H' to h(hc), 'h' to h(hs),
            'T' to h(sh), 't' to h(st), 'P' to h("#3a4a6b"), 'p' to h("#2a3650"), 'B' to h("#3b2a22"),
            'W' to h("#ffffff"), 'R' to h("#c9584b"),
        )
    }

    /** Desenha o bonequinho com os pés em (x, y+18). passo: 0 parado, 1 e 2 andando. */
    fun desenha(c: PixelCanvas, a: Avatar, x: Int, y: Int, passo: Int = 0, flip: Boolean = false, alpha: Float = 1f, sombra: Boolean = true) {
        val pal = paleta(a)
        if (sombra) for (i in 1..10) c.shade(x + i, y + 18, 0.72f)
        val corpo = when (passo) { 1 -> "corpo_passo1"; 2 -> "corpo_passo2"; else -> "corpo_parado" }
        val dy = if (passo == 0) 0 else 0
        c.blit(Sprites[corpo], x, y + dy, pal, flip, alpha)
        if (a.saia) c.blit(Sprites["saia"], x, y + dy, pal, flip, alpha)
        val hy = if (a.cabelo == "cabelo_coque") -2 else 0
        if (Sprites.has(a.cabelo)) c.blit(Sprites[a.cabelo], x, y + dy + hy, pal, flip, alpha)
    }
}
