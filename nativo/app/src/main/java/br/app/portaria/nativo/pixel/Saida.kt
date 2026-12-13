package br.app.portaria.nativo.pixel

/** Tela de saída: a frente da empresa inteira; quem sai passa pelo portão e vai embora. */
class Saida : Cena {
    override val w = Rua.W
    override val h = Rua.H
    val rua = Rua(auto = true).also { it.dono = this }
    private var lado = false

    private var lista: List<Pair<String, String>> = emptyList()
    private var modelo: Rua? = null

    /** Carros no pátio: os mesmos e nas mesmas vagas da tela inicial ([modelo]). */
    fun sync(dentroDeCarro: List<Pair<String, String>>, modelo: Rua? = null) {
        lista = dentroDeCarro; this.modelo = modelo
        rua.syncVagas(dentroDeCarro, modelo)
    }

    /** [esquerda]: para que lado vai embora (o mesmo que aparece na tela inicial). */
    fun sai(id: String, av: Avatar, carro: String?, garupa: Avatar? = null, caronas: List<Avatar> = emptyList(), esquerda: Boolean = run { lado = !lado; lado }) {
        if (carro != null) rua.saiDeCarro(id, carro, esquerda, av, garupa, caronas = caronas) else rua.saiAPe(id, av, esquerda)
    }

    override fun passo(dt: Float) {
        rua.passo(dt)
        if (modelo != null) rua.syncVagas(lista, modelo)
    }

    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        rua.desenha(t, 0, 0, Rua.W, minuto)
    }
}
