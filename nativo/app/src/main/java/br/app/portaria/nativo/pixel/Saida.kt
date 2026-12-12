package br.app.portaria.nativo.pixel

/** Tela de saída: a frente da empresa inteira; quem sai passa pelo portão e vai embora. */
class Saida : Cena {
    override val w = Rua.W
    override val h = Rua.H
    val rua = Rua(auto = true)
    private var lado = false

    fun sync(dentroDeCarro: List<Pair<String, String>>) = rua.syncVagas(dentroDeCarro)

    fun sai(id: String, av: Avatar, carro: String?, garupa: Avatar? = null) {
        lado = !lado
        if (carro != null) rua.saiDeCarro(id, carro, lado, av, garupa) else rua.saiAPe(id, av, lado)
    }

    override fun passo(dt: Float) = rua.passo(dt)

    override fun desenha(t: Tela, minuto: Int) {
        t.semRecorte()
        rua.desenha(t, 0, 0, Rua.W, minuto)
    }
}
