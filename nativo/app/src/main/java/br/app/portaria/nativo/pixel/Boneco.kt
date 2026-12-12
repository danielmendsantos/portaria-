package br.app.portaria.nativo.pixel

import org.json.JSONArray
import kotlin.random.Random

/** Como o boneco de uma pessoa é montado (peças do gerador LPC, com cores trocadas). */
data class Avatar(
    val fem: Boolean = false,
    val pele: Int = 2,
    val cabelo: String = "parted",
    val corCabelo: Int = 1,
    val olho: Int = 0,
    val camisa: String = "polo",
    val corCamisa: Int = 4,
    val corCalca: Int = 5,
    val saia: Boolean = false,
    // acessórios ("" = nenhum)
    val chapeu: String = "",
    val oculos: String = "",
    val barba: String = "",
) {
    companion object {
        val CHAPEUS = listOf("" to "Nenhum", "bowler" to "Chapéu", "tophat" to "Cartola", "bandana" to "Bandana")
        val OCULOS = listOf("" to "Nenhum", "glasses" to "Óculos", "sunglasses" to "Escuros", "nerd" to "Quadrado", "round" to "Redondo")
        val BARBAS = listOf("" to "Nenhuma", "5oclock_shadow" to "Por fazer", "beard" to "Barba", "mustache" to "Bigode", "handlebar" to "Bigodão")

        /** O controlador de acesso de sempre (camisa social azul, calça grafite). */
        val CONTROLADOR = Avatar(fem = false, pele = 1, cabelo = "parted", corCabelo = 2, olho = 0, camisa = "social", corCamisa = 5, corCalca = 2)

        val CABELOS_M = listOf(
            "parted" to "Social", "buzzcut" to "Raspado", "flat_top_fade" to "Degradê", "spiked" to "Espetado",
            "curly_short" to "Cacheado", "bedhead" to "Bagunçado", "messy1" to "Despenteado", "afro" to "Black power", "balding" to "Calvo",
        )
        val CABELOS_F = listOf(
            "long" to "Longo", "long_straight" to "Liso", "ponytail" to "Rabo de cavalo", "high_ponytail" to "Rabo alto",
            "bob" to "Chanel", "bangs_bun" to "Coque", "braid" to "Trança", "curly_long" to "Cacheado longo", "pixie" to "Curtinho",
            "shoulderl" to "De lado",
        )
        val CAMISAS = listOf(
            "polo" to "Polo", "tshirt" to "Camiseta", "vneck" to "Gola V", "manga" to "Manga longa", "social" to "Social",
        )
        val NOMES_PELE = listOf("Clara", "Bege", "Oliva", "Morena clara", "Morena", "Marrom", "Negra")
        val NOMES_CABELO = listOf("Preto", "Castanho escuro", "Castanho", "Castanho claro", "Loiro", "Ruivo", "Grisalho", "Branco")
        val NOMES_OLHO = listOf("Castanhos", "Azuis", "Verdes", "Cinza")
        val NOMES_ROUPA = listOf(
            "Branca", "Preta", "Grafite", "Cinza", "Marinho", "Azul", "Celeste", "Petróleo", "Verde", "Musgo",
            "Vermelha", "Vinho", "Laranja", "Amarela", "Rosa", "Roxa", "Areia", "Marrom",
        )
        private val CALCAS = listOf(4, 5, 1, 2, 3, 16, 17)

        fun nomeCabelo(id: String) = (CABELOS_M + CABELOS_F).firstOrNull { it.first == id }?.second ?: id

        fun aleatorio(fem: Boolean, r: Random = Random.Default): Avatar {
            val cab = if (fem) CABELOS_F else CABELOS_M
            val corCab = when (r.nextInt(10)) { in 0..3 -> 0; 4, 5 -> 1; 6 -> 2; 7 -> 3; 8 -> 4; else -> r.nextInt(5, 8) }
            return Avatar(
                fem = fem,
                pele = r.nextInt(7),
                cabelo = cab[if (!fem && r.nextInt(12) == 0) cab.size - 1 else r.nextInt(if (fem) cab.size else cab.size - 1)].first,
                corCabelo = corCab,
                olho = if (r.nextInt(4) == 0) r.nextInt(1, 4) else 0,
                camisa = CAMISAS[r.nextInt(CAMISAS.size)].first,
                corCamisa = r.nextInt(18),
                corCalca = CALCAS[r.nextInt(CALCAS.size)],
                saia = fem && r.nextInt(3) == 0,
            )
        }

        /** Sempre o mesmo boneco para o mesmo nome (para quem ainda não tem um). */
        fun doNome(nome: String, fem: Boolean) = aleatorio(fem, Random(nome.lowercase().hashCode()))
    }
}

/** As cores das peças. A primeira lista de cada grupo é a cor original do desenho. */
object Paletas {
    private var ok = false
    lateinit var base: Map<String, IntArray>
    lateinit var pele: List<IntArray>
    lateinit var cabelo: List<IntArray>
    lateinit var olho: List<IntArray>
    lateinit var roupa: List<IntArray>

    fun carrega() {
        if (ok) return
        val j = Arte.json("lpc/paletas.json")
        fun arr(a: JSONArray) = IntArray(a.length()) { C.hex(a.getString(it)) }
        fun lista(k: String): List<IntArray> { val a = j.optJSONArray(k) ?: JSONArray(); return (0 until a.length()).map { arr(a.getJSONArray(it)) } }
        val b = j.optJSONObject("base")
        base = if (b == null) emptyMap() else b.keys().asSequence().associateWith { arr(b.getJSONArray(it)) }
        pele = lista("pele"); cabelo = lista("cabelo"); olho = lista("olho"); roupa = lista("roupa")
        ok = base.isNotEmpty()
    }

    /** Cor para mostrar no botão de escolha. */
    fun amostra(l: List<IntArray>, i: Int): Int {
        carrega()
        val p = l.getOrNull(i) ?: return 0xFF888888.toInt()
        return p[(p.size * 2 / 3).coerceAtMost(p.size - 1)]
    }
}

enum class Anim(val arq: String, val quadros: Int) { ANDA("walk", 9), PARADO("idle", 2), SENTA("sit", 3), APERTA("thrust", 8) }

/** Monta as folhas de animação de cada boneco (uma vez só) e desenha. */
object Boneco {
    /** As folhas de cada animação são montadas só quando alguém usa. */
    private class Folhas(val a: Avatar) {
        private val m = HashMap<Anim, Img>()
        operator fun get(an: Anim): Img = m.getOrPut(an) { monta(a, an) }
    }
    private val cache = object : LinkedHashMap<Avatar, Folhas>(32, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Avatar, Folhas>?) = size > 48
    }
    private val cabecas = HashMap<Avatar, Img>()

    private class Camada(val z: Int, val arq: String, val cores: List<Pair<String, IntArray>>)

    private fun camadas(a: Avatar, an: Anim): List<Camada> {
        Paletas.carrega()
        val sx = if (a.fem) "female" else "male"
        val fino = if (a.fem) "thin" else "male"
        val n = an.arq
        val pele = "body" to Paletas.pele.getOrElse(a.pele) { Paletas.pele[0] }
        val cab = "hair" to Paletas.cabelo.getOrElse(a.corCabelo) { Paletas.cabelo[0] }
        val olho = "eye" to Paletas.olho.getOrElse(a.olho) { Paletas.olho[0] }
        val camisa = "cloth" to Paletas.roupa.getOrElse(a.corCamisa) { Paletas.roupa[0] }
        val calca = "cloth" to Paletas.roupa.getOrElse(a.corCalca) { Paletas.roupa[0] }
        val sapato = "cloth" to Paletas.roupa[if (a.corCalca == 1 || a.corCalca == 2) 17 else 1]
        val top = when (a.camisa) {
            "tshirt" -> "shortsleeve/tshirt"; "vneck" -> "shortsleeve/tshirt_vneck"; "manga" -> "longsleeve/longsleeve"
            "social" -> "longsleeve/longsleeve2_buttoned"; else -> "shortsleeve/shortsleeve_polo"
        }
        val l = arrayListOf(
            Camada(10, "lpc/body/bodies/$sx/$n.png", listOf(pele)),
            Camada(15, "lpc/feet/shoes/basic/$fino/$n.png", listOf(sapato)),
            Camada(20, if (a.saia) "lpc/legs/skirts/plain/$fino/$n.png" else "lpc/legs/pants/$fino/$n.png", listOf(calca)),
            Camada(35, "lpc/torso/clothes/$top/$sx/$n.png", listOf(camisa)),
            Camada(100, "lpc/head/heads/human/$sx/$n.png", listOf(pele, olho)),
            Camada(106, "lpc/eyes/eyebrows/${if (a.fem) "thin" else "thick"}/adult/$n.png", listOf(cab)),
        )
        val h = "lpc/hair/${a.cabelo}/adult"
        if (Arte.img("$h/fg/$n.png") != null) {
            l.add(Camada(9, "$h/bg/$n.png", listOf(cab))); l.add(Camada(120, "$h/fg/$n.png", listOf(cab)))
        } else l.add(Camada(120, "$h/$n.png", listOf(cab)))
        when (a.barba) {
            "beard" -> "lpc/beards/beard/basic"; "5oclock_shadow" -> "lpc/beards/beard/5oclock_shadow"
            "mustache" -> "lpc/beards/mustache/basic"; "handlebar" -> "lpc/beards/mustache/handlebar"; else -> null
        }?.let { l.add(Camada(110, "$it/$n.png", listOf(cab))) }
        if (a.oculos.isNotEmpty()) l.add(Camada(112, "lpc/facial/glasses/${a.oculos}/adult/$n.png", emptyList()))
        when (a.chapeu) {
            "bowler" -> "lpc/hat/formal/bowler/adult"; "tophat" -> "lpc/hat/formal/tophat/adult"; "bandana" -> "lpc/hat/cloth/bandana/adult"; else -> null
        }?.let { l.add(Camada(130, "$it/$n.png", emptyList())) }
        return l.sortedBy { it.z }
    }

    /** Troca as cores de uma peça: cada cor original vira a cor do mesmo tom na paleta escolhida. */
    private fun pinta(src: Img, cores: List<Pair<String, IntArray>>): Img {
        val pares = ArrayList<Pair<Int, Int>>()
        for ((mat, alvo) in cores) {
            val b = Paletas.base[mat] ?: continue
            for (i in b.indices) pares.add(b[i] to alvo[i.coerceAtMost(alvo.size - 1)])
        }
        val troca = HashMap<Int, Int>()
        val o = Img(src.w, src.h)
        for (i in src.px.indices) {
            val c = src.px[i]
            val a = c ushr 24
            if (a == 0) continue
            val rgb = c and 0xFFFFFF
            val novo = troca.getOrPut(rgb) {
                var melhor = -1; var dist = 7
                for ((s, t) in pares) { val d = C.perto(s, c); if (d < dist) { dist = d; melhor = t } }
                if (melhor == -1) rgb else melhor and 0xFFFFFF
            }
            o.px[i] = (a shl 24) or novo
        }
        return o
    }

    private fun monta(a: Avatar, an: Anim): Img {
        var out: Img? = null
        for (c in camadas(a, an)) {
            val im = Arte.img(c.arq) ?: continue
            val p = pinta(im, c.cores)
            val o = out ?: Img(p.w, p.h).also { out = it }
            for (i in 0 until minOf(o.px.size, p.px.size)) {
                val s = p.px[i]; val sa = s ushr 24
                if (sa == 0) continue
                if (sa == 255 || o.px[i] ushr 24 == 0) o.px[i] = s
                else o.px[i] = C.mix(o.px[i], s, sa / 255f)
            }
        }
        return out ?: Img(64 * an.quadros, 256)
    }

    private fun folha(a: Avatar, an: Anim): Img = synchronized(cache) { cache.getOrPut(a) { Folhas(a) }[an] }

    /**
     * Desenha com os pés em (x, y). dir: 0 cima, 1 esquerda, 2 baixo, 3 direita.
     */
    fun desenha(t: Tela, a: Avatar, an: Anim, dir: Int, quadro: Int, x: Int, y: Int, alpha: Float = 1f, sombra: Boolean = true, esc: Int = 1) {
        val f = folha(a, an)
        if (sombra) t.sombra(x, y - esc, 9 * esc, 3 * esc, .35f * alpha)
        val q = quadro.mod(an.quadros)
        if (esc == 1) t.img(f, x - 32, y - 62, q * 64, dir.coerceIn(0, 3) * 64, 64, 64, alpha = alpha)
        else t.imgEsc(f, x - 32 * esc, y - 62 * esc, q * 64, dir.coerceIn(0, 3) * 64, 64, 64, esc, alpha = alpha)
    }

    /** Só as [linhas] de cima do quadro (cabeça, tronco e braços), descidas [dy] pixels. */
    fun desenhaParte(t: Tela, a: Avatar, an: Anim, dir: Int, quadro: Int, x: Int, y: Int, linhas: Int, dy: Int, alpha: Float = 1f) {
        val f = folha(a, an)
        t.img(f, x - 32, y - 62 + dy, quadro.mod(an.quadros) * 64, dir.coerceIn(0, 3) * 64, 64, linhas, alpha = alpha)
    }

    /** Só o rosto, para a lista de nomes. */
    fun cabeca(a: Avatar): Img = synchronized(cabecas) {
        cabecas.getOrPut(a) { folha(a, Anim.ANDA).recorte(16, 128 + 6, 32, 32) }
    }

    /** O boneco inteiro parado de frente (para o cadastro). */
    fun quadro(a: Avatar, an: Anim, dir: Int, q: Int): Img = folha(a, an).recorte(q.mod(an.quadros) * 64, dir * 64, 64, 64)
}
