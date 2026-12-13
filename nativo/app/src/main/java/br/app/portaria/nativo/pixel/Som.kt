package br.app.portaria.nativo.pixel

/**
 * Os sons do app. As cenas só dizem "tocou o portão", "o carro ligou"... e aqui decide se toca:
 * só a cena que está na tela faz barulho, e nada toca se o som estiver desligado nos Ajustes.
 * Quem toca de verdade é o [Tocador] (no celular, um SoundPool; nos testes, ninguém).
 */
object Som {
    interface Tocador {
        fun toca(nome: String, volume: Float)
        /** Sons de fundo em loop: nome -> volume (0 = parado). */
        fun fundos(vol: Map<String, Float>)
    }

    var tocador: Tocador? = null
    /** Som desligado nos Ajustes. */
    var mudo = false
        set(v) { field = v; if (v) tocador?.fundos(emptyMap()) }
    /** A cena que está na tela (só ela faz barulho). */
    var ouvindo: Any? = null
    /** A tela mostra a parte de fora (rua, portão, pátio): a chuva e o trovão soam mais alto. */
    var laFora = true
    /** O que tocou por último (para os testes). */
    val historico = ArrayList<String>()

    fun toca(nome: String, de: Any? = null, volume: Float = 1f) {
        if (de != null && de !== ouvindo) return
        historico.add(nome); if (historico.size > 200) historico.removeAt(0)
        if (mudo) return
        tocador?.toca(nome, volume)
    }

    fun fundos(vol: Map<String, Float>) { tocador?.fundos(if (mudo) emptyMap() else vol) }

    /** Carro ou moto (a cor da moto vem como "moto:..."). */
    fun veiculo(cor: String?) = if (cor?.startsWith("moto") == true) "moto" else "carro"
}
