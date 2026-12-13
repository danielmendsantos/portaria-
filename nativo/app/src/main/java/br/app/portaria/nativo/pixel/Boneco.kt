package br.app.portaria.nativo.pixel

import kotlin.random.Random

/**
 * Como o boneco de uma pessoa é montado: corpo base, uniforme NAS (camiseta azul),
 * calça ou saia, calçado, casaco opcional e cabelo, cada peça com a cor escolhida.
 * As cores são índices nas listas do companion.
 */
data class Avatar(
    val fem: Boolean = false,
    val pele: Int = 1,
    val cabelo: String = "curto_liso",
    val corCabelo: Int = 0,
    val baixo: String = "calca",
    val corBaixo: Int = 0,
    val corPe: Int = 0,
    val casaco: String = "",
    val corCasaco: Int = 0,
) {
    val saia get() = baixo != "calca"

    companion object {
        val CABELOS_M = listOf(
            "curto_liso" to "Curto liso", "curto_repicado" to "Repicado", "espetado" to "Espetado",
            "social" to "Social", "militar" to "Militar", "topete" to "Topete",
        )
        val CABELOS_F = listOf(
            "rosa" to "Maria-chiquinha", "morena" to "Coque", "ruiva" to "Longo", "verde" to "Chanel",
            "jaleco" to "Preso", "laranja" to "Solto",
        )
        val BAIXOS = listOf("calca" to "Calça", "saia" to "Saia", "saia_curta" to "Saia curta", "saia_longa" to "Saia longa")
        val CASACOS = listOf("" to "Sem casaco", "jaqueta" to "Jaqueta", "jaleco" to "Jaleco", "moletom" to "Moletom")

        val PELES = listOf(
            "Clara" to 0xFAD7B9, "Bege" to 0xE8BE9B, "Morena clara" to 0xCD9670, "Morena" to 0xA57050, "Negra" to 0x7D523C,
        )
        val CORES_CABELO = listOf(
            "Preto" to 0x1E1C22, "Castanho escuro" to 0x463026, "Castanho" to 0x784E32, "Castanho claro" to 0xA07048,
            "Loiro" to 0xE1BE78, "Ruivo" to 0xBE5A32, "Grisalho" to 0x96969C, "Platinado" to 0xECE2C0, "Vinho" to 0x6E2834,
        )
        val CORES_CALCA = listOf(
            "Jeans" to 0x3C5A96, "Preta" to 0x2A2A30, "Cáqui" to 0x96825A, "Cinza" to 0x737378, "Marrom" to 0x644632, "Marinho" to 0x283252,
        )
        val CORES_SAIA = listOf(
            "Preta" to 0x2A2A30, "Marinho" to 0x283252, "Vinho" to 0x6E2834, "Cinza" to 0x737378, "Cáqui" to 0x96825A, "Vermelha" to 0x963232,
        )
        val CORES_PE = listOf("Preto" to 0x232020, "Marrom" to 0x5F3E28, "Branco" to 0xE1E1E4, "Cinza" to 0x78787D)
        val CORES_CASACO = mapOf(
            "jaqueta" to listOf("Marrom" to 0x784632, "Preta" to 0x323238, "Jeans" to 0x506EA0, "Oliva" to 0x5F693C),
            "jaleco" to listOf("Branco" to 0xEEEEF2),
            "moletom" to listOf("Cinza" to 0x7D7D82, "Preto" to 0x303036, "Verde" to 0x466E46, "Vinho" to 0x6E2D37, "Bege" to 0xBEAA82),
        )

        fun coresBaixo(baixo: String) = if (baixo == "calca") CORES_CALCA else CORES_SAIA
        fun coresCasaco(c: String) = CORES_CASACO[c] ?: emptyList()

        /** O controlador de acesso de sempre: cabelo curto preto, calça preta, bota preta. */
        val CONTROLADOR = Avatar(fem = false, pele = 1, cabelo = "curto_liso", corCabelo = 0, baixo = "calca", corBaixo = 1, corPe = 0)

        fun nomeCabelo(id: String) = (CABELOS_M + CABELOS_F).firstOrNull { it.first == id }?.second ?: id

        fun aleatorio(fem: Boolean, r: Random = Random.Default): Avatar {
            val cab = if (fem) CABELOS_F else CABELOS_M
            val baixo = if (!fem || r.nextFloat() < .45f) "calca" else listOf("saia", "saia_curta", "saia_longa")[r.nextInt(3)]
            val casaco = if (r.nextBoolean()) listOf("jaqueta", "jaleco", "moletom")[r.nextInt(3)] else ""
            return Avatar(
                fem = fem,
                pele = r.nextInt(PELES.size),
                cabelo = cab[r.nextInt(cab.size)].first,
                corCabelo = r.nextInt(CORES_CABELO.size),
                baixo = baixo,
                corBaixo = r.nextInt(coresBaixo(baixo).size),
                corPe = r.nextInt(CORES_PE.size),
                casaco = casaco,
                corCasaco = if (casaco.isEmpty()) 0 else r.nextInt(coresCasaco(casaco).size),
            )
        }

        /** Sempre o mesmo boneco para o mesmo nome (para quem ainda não tem um). */
        fun doNome(nome: String, fem: Boolean) = aleatorio(fem, Random(nome.lowercase().hashCode()))
    }
}

enum class Anim(val quadros: Int) { ANDA(9), PARADO(2), SENTA(3), APERTA(8) }

/**
 * Monta a folha de cada boneco (uma vez só) a partir das camadas em assets/boneco e desenha.
 * Folha: 3 colunas (passo) × 4 linhas (0 frente, 1 esquerda, 2 direita, 3 costas), quadros de 48×80.
 */
object Boneco {
    private const val QW = 48
    private const val QH = 80
    private const val TOPO = 12   // primeira linha útil do quadro
    private const val PE = 74     // linha dos pés

    private val cache = object : LinkedHashMap<Avatar, Img>(32, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Avatar, Img>?) = size > 64
    }
    private val cabecas = HashMap<Avatar, Img>()
    private val TONS = floatArrayOf(.28f, .5f, .75f, 1f, 1.25f)

    private fun rgb(l: List<Pair<String, Int>>, i: Int) = l.getOrNull(i)?.second ?: l.firstOrNull()?.second ?: 0x808080

    private fun canal(v: Int, f: Float) = (v * f).toInt().coerceIn(0, 255)

    /** Camada em tons de cinza (índice 0..4) pintada com a cor escolhida. */
    private fun indice(o: Img, arq: String, cor: Int) {
        val im = Arte.img("boneco/$arq.png") ?: return
        val pal = IntArray(5) { k -> C.rgb(canal(cor shr 16 and 255, TONS[k]), canal(cor shr 8 and 255, TONS[k]), canal(cor and 255, TONS[k])) }
        for (i in 0 until minOf(o.px.size, im.px.size)) {
            val s = im.px[i]
            if (s ushr 24 < 128) continue
            o.px[i] = pal[((((s shr 16) and 255) + 30) / 60).coerceIn(0, 4)]
        }
    }

    /** Camada colorida; com [tinta], a cor é multiplicada (tom de pele). */
    private fun direta(o: Img, arq: String, tinta: Int? = null) {
        val im = Arte.img("boneco/$arq.png") ?: return
        val fr = tinta?.let { floatArrayOf((it shr 16 and 255) / 250f, (it shr 8 and 255) / 215f, (it and 255) / 185f) }
        for (i in 0 until minOf(o.px.size, im.px.size)) {
            val s = im.px[i]
            if (s ushr 24 < 128) continue
            o.px[i] = if (fr == null) s or 0xFF000000.toInt()
            else C.rgb(canal(C.r(s), fr[0]), canal(C.g(s), fr[1]), canal(C.b(s), fr[2]))
        }
    }

    private fun monta(a: Avatar): Img {
        val o = Img(QW * 3, QH * 4)
        direta(o, "base", rgb(Avatar.PELES, a.pele))
        direta(o, "olhos")
        val b = if (Avatar.BAIXOS.any { it.first == a.baixo }) a.baixo else "calca"
        val corB = rgb(Avatar.coresBaixo(b), a.corBaixo)
        val corP = rgb(Avatar.CORES_PE, a.corPe)
        if (b == "calca") {
            direta(o, "camisa"); indice(o, "baixo_$b", corB); indice(o, "pe_$b", corP)
        } else {
            indice(o, "baixo_$b", corB); indice(o, "pe_$b", corP); direta(o, "camisa")
        }
        if (a.casaco.isNotEmpty()) indice(o, "casaco_${a.casaco}", rgb(Avatar.coresCasaco(a.casaco), a.corCasaco))
        indice(o, "cab_${a.cabelo}", rgb(Avatar.CORES_CABELO, a.corCabelo))
        return o
    }

    private fun folha(a: Avatar): Img = synchronized(cache) { cache.getOrPut(a) { monta(a) } }

    /** dir do jogo (0 cima, 1 esquerda, 2 baixo, 3 direita) → linha da folha. */
    private fun linha(dir: Int) = intArrayOf(3, 1, 0, 2)[dir.coerceIn(0, 3)]

    private fun coluna(an: Anim, q: Int): Int = when (an) {
        Anim.ANDA -> { val k = q.mod(9); if (k == 0) 1 else intArrayOf(0, 1, 2, 1)[((k - 1) / 2) % 4] }
        else -> 1
    }

    /** Desenha com os pés em (x, y). dir: 0 cima, 1 esquerda, 2 baixo, 3 direita. */
    fun desenha(t: Tela, a: Avatar, an: Anim, dir: Int, quadro: Int, x: Int, y: Int, alpha: Float = 1f, sombra: Boolean = true, esc: Int = 1) {
        val f = folha(a)
        val sx = coluna(an, quadro) * QW
        val sy = linha(dir) * QH
        if (sombra) t.sombra(x, y - esc, 9 * esc, 3 * esc, .35f * alpha)
        // sentado: só da cabeça até o quadril, um pouco mais baixo
        val desce = if (an == Anim.SENTA) 10 else 0
        val h = if (an == Anim.SENTA) 46 else QH - TOPO - 2
        if (esc == 1) t.img(f, x - QW / 2, y - PE + TOPO + desce, sx, sy + TOPO, QW, h, alpha = alpha)
        else t.imgEsc(f, x - QW / 2 * esc, y - (PE - TOPO - desce) * esc, sx, sy + TOPO, QW, h, esc, alpha = alpha)
    }

    /** Só a parte de cima (cabeça, tronco e braços), descida [dy] pixels. */
    fun desenhaParte(t: Tela, a: Avatar, an: Anim, dir: Int, quadro: Int, x: Int, y: Int, linhas: Int, dy: Int, alpha: Float = 1f) {
        val f = folha(a)
        t.img(f, x - QW / 2, y - PE + TOPO + 10 + dy, coluna(an, quadro) * QW, linha(dir) * QH + TOPO, QW, (linhas - 2).coerceIn(1, 46), alpha = alpha)
    }

    /** Só o rosto, para a lista de nomes. */
    fun cabeca(a: Avatar): Img = synchronized(cabecas) {
        cabecas.getOrPut(a) { folha(a).recorte(QW + 8, TOPO, 32, 32) }
    }

    /** O boneco inteiro num quadro de 64×64, pés embaixo (para o cadastro). */
    fun quadro(a: Avatar, an: Anim, dir: Int, q: Int): Img {
        val f = folha(a)
        return f.recorte(coluna(an, q) * QW - 8, linha(dir) * QH + TOPO, 64, 64).also { o ->
            // tira o que vazou dos quadros vizinhos
            for (y in 0 until 64) for (x in 0 until 64) if (x < 8 || x >= 56) o.px[y * 64 + x] = 0
        }
    }
}
