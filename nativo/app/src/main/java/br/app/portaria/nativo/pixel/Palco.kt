package br.app.portaria.nativo.pixel

import kotlin.random.Random

/** Quem aparece numa cena e para onde vai. */
class Palco(val cena: Cena, private val max: Int = 8) {
    val gente = ArrayList<Andante>()
    private val r = Random(cena.nome.hashCode())
    private var fila = ArrayDeque<Pair<String, Avatar>>()
    private var proximo = 0f
    private var ultimaLista: List<Pair<String, Avatar>> = emptyList()
    private var iniciado = false

    /** Lista de quem deve estar na cena agora (id, bonequinho). */
    fun sync(lista: List<Pair<String, Avatar>>, chegando: Boolean = false) {
        ultimaLista = lista
        if (cena.nome == "saida") return syncSaida(lista)
        val mostrar = lista.take(max)
        val ids = mostrar.map { it.first }.toSet()
        // quem não está mais na lista some (a menos que esteja animando)
        gente.removeAll { it.id !in ids && it.modo == Andante.Modo.VAGANDO }
        for ((id, av) in mostrar) {
            val g = gente.firstOrNull { it.id == id && it.modo != Andante.Modo.ENTRANDO && it.modo != Andante.Modo.SAINDO }
            if (g != null) { g.avatar = av; continue }
            if (gente.any { it.id == id }) continue
            val a = if (chegando && iniciado) {
                Andante(id, av, cena.porta[0] - 6f, cena.porta[1] - 18f).also { it.alvo(cena, r); it.modo = Andante.Modo.CHEGANDO }
            } else {
                Andante(id, av, 0f, 0f).also { it.alvo(cena, r); it.x = it.tx; it.y = it.ty; it.espera = r.nextFloat() * 3f }
            }
            gente.add(a)
        }
        iniciado = true
    }

    private fun syncSaida(lista: List<Pair<String, Avatar>>) {
        // na saída, os últimos que saíram vão embora pela calçada, um de cada vez
        val ids = lista.take(max).map { it.first }.toSet()
        gente.removeAll { it.id !in ids }
        fila = ArrayDeque(lista.take(max).filter { p -> gente.none { it.id == p.first } })
    }

    /** A pessoa entra na empresa: anda até a porta e some. */
    fun entra(id: String, av: Avatar) {
        val g = gente.firstOrNull { it.id == id } ?: Andante(id, av, cena.chegada[0].toFloat(), cena.chegada[1].toFloat()).also { gente.add(it) }
        g.alpha = 1f; g.fim = false
        g.vai(cena.porta[0] - 6f, cena.porta[1] - 18f, Andante.Modo.ENTRANDO)
    }

    /** A pessoa sai: anda até a porta e some. */
    fun sai(id: String, av: Avatar) {
        val g = gente.firstOrNull { it.id == id } ?: Andante(id, av, cena.porta[0] - 6f, cena.porta[1] - 18f).also { it.alvo(cena, r); it.x = it.tx; it.y = it.ty; gente.add(it) }
        g.alpha = 1f; g.fim = false
        g.vai(cena.porta[0] - 6f, cena.porta[1] - 18f, Andante.Modo.SAINDO)
    }

    fun passo(dt: Float) {
        for (g in gente) g.passo(dt, cena, r)
        gente.removeAll { it.fim }
        if (cena.nome == "saida") {
            proximo -= dt
            if (proximo <= 0f && gente.size < 4) {
                if (fila.isEmpty()) fila = ArrayDeque(ultimaLista.take(max).filter { p -> gente.none { it.id == p.first } })
                fila.removeFirstOrNull()?.let { (id, av) ->
                    val a = Andante(id, av, cena.porta[0] - 6f, cena.porta[1] - 18f)
                    val gy = cena.gente[2] + r.nextInt((cena.gente[3] - cena.gente[2] + 1).coerceAtLeast(1))
                    a.vai(cena.saida[0].toFloat(), gy.toFloat(), Andante.Modo.INDO_EMBORA)
                    gente.add(a)
                }
                proximo = 2.2f + r.nextFloat() * 2.5f
            }
        }
    }
}
