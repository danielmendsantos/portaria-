package br.app.portaria.nativo.dados

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.app.portaria.nativo.pixel.Avatar
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.UUID

/** Veículo da pessoa: carro ou moto. */
data class Carro(val placa: String, val modelo: String, val cor: String, val tipo: String = "carro") {
    val moto get() = tipo == "moto"
    val nome get() = if (moto) "moto" else "carro"
}

data class Pessoa(
    val id: String = UUID.randomUUID().toString(),
    val nome: String,
    val tipo: String = "funcionario", // funcionario | visitante
    val setor: String = "",
    val avatar: Avatar,
    val carro: Carro? = null,
    val teste: Boolean = false,
)

data class Visita(
    val id: String = UUID.randomUUID().toString(),
    val pid: String,
    val nome: String,
    val entrada: Long,
    val saida: Long? = null,
    val deCarro: Boolean = false,
    val placa: String = "",
    val por: String = "",
    /** id da pessoa que estava dirigindo, se esta pessoa veio (ou saiu) de carona. */
    val motorista: String = "",
    /** id de quem estava dirigindo na saída, se saiu de carona. */
    val saiuCom: String = "",
)

fun inicioDoDia(t: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Todos os dados do app. Salva num arquivo JSON dentro do app. */
class Repo(private val arquivo: File?) {
    val pessoas = mutableStateListOf<Pessoa>()
    val visitas = mutableStateListOf<Visita>()
    var porteiro by mutableStateOf("Porteiro de teste")
    /** Como o controlador de acesso aparece na guarita (roupa, cabelo, acessórios). */
    var controlador by mutableStateOf(Avatar.CONTROLADOR)
    var agora: () -> Long = { System.currentTimeMillis() }

    init { carregar() }

    /** Quem está dentro agora (entrou hoje e não saiu). */
    fun dentro(): List<Visita> {
        val d0 = inicioDoDia(agora())
        return visitas.filter { it.entrada >= d0 && it.saida == null }
    }

    fun saidasHoje(): List<Visita> {
        val d0 = inicioDoDia(agora())
        return visitas.filter { it.entrada >= d0 && it.saida != null }.sortedByDescending { it.saida }
    }

    fun estaDentro(pid: String) = dentro().any { it.pid == pid }

    /** Quem já entrou hoje (esteja dentro ou já tenha saído): só volta para o início amanhã. */
    fun entrouHoje(): Set<String> {
        val d0 = inicioDoDia(agora())
        return visitas.filter { it.entrada >= d0 }.map { it.pid }.toSet()
    }

    fun pessoa(id: String) = pessoas.firstOrNull { it.id == id }

    fun entrar(p: Pessoa, deCarro: Boolean = false, motorista: String = ""): Visita? {
        if (p.id in entrouHoje()) return null
        val v = Visita(pid = p.id, nome = p.nome, entrada = agora(), deCarro = deCarro, placa = if (deCarro) p.carro?.placa ?: "" else "", por = porteiro,
            motorista = motorista)
        visitas.add(v); salvar(); return v
    }

    /** Quem está dentro e entrou de carona com [pid]. */
    fun caronasDe(pid: String) = dentro().filter { it.motorista == pid }

    fun sair(pid: String, saiuCom: String = ""): Visita? {
        val i = visitas.indexOfFirst { it.pid == pid && it.saida == null && it.entrada >= inicioDoDia(agora()) }
        if (i < 0) return null
        val v = visitas[i].copy(saida = agora(), saiuCom = saiuCom)
        visitas[i] = v; salvar(); return v
    }

    fun desfazer(v: Visita, eraEntrada: Boolean) {
        val i = visitas.indexOfFirst { it.id == v.id }
        if (i < 0) return
        if (eraEntrada) visitas.removeAt(i) else visitas[i] = visitas[i].copy(saida = null, saiuCom = "")
        salvar()
    }

    fun salvarPessoa(p: Pessoa) {
        val i = pessoas.indexOfFirst { it.id == p.id }
        if (i >= 0) pessoas[i] = p else pessoas.add(p)
        salvar()
    }

    /** Apaga a pessoa (e o veículo dela vai junto). O histórico continua. */
    fun apagarPessoa(id: String) { pessoas.removeAll { it.id == id }; salvar() }

    fun nomeExiste(nome: String, menos: String? = null) =
        pessoas.any { it.id != menos && it.nome.trim().equals(nome.trim(), ignoreCase = true) }

    fun placaExiste(placa: String, menos: String? = null) =
        placa.isNotBlank() && pessoas.any { it.id != menos && it.carro?.placa.equals(placa, ignoreCase = true) }

    // ---------- dados de teste ----------
    fun carregarTeste() {
        val r = kotlin.random.Random(2026)
        val nomes = listOf(
            "Ana Souza" to true, "Bruno Lima" to false, "Carla Dias" to true, "Diego Alves" to false,
            "Elisa Rocha" to true, "Fábio Nunes" to false, "Gabi Torres" to true, "Hugo Martins" to false,
            "Iara Gomes" to true, "João Pedro" to false, "Karen Melo" to true, "Lucas Prado" to false,
            "Marta Silva" to true, "Nelson Cruz" to false,
        )
        val setores = listOf("Locação", "Oficina", "Expedição", "Financeiro", "Manutenção")
        for ((i, par) in nomes.withIndex()) {
            val (n, fem) = par
            if (nomeExiste(n)) continue
            val carro = if (i % 4 == 1) Carro(placa = "TST${i}A${10 + i}", modelo = listOf("Gol", "Onix", "HB20", "Strada")[i % 4], cor = "Prata")
                else if (i == 3 || i == 11) Carro(placa = "MTO${i}B${20 + i}", modelo = "CG 160", cor = "Vermelha", tipo = "moto") else null
            pessoas.add(Pessoa(nome = n, tipo = if (i % 6 == 5) "visitante" else "funcionario", setor = setores[i % setores.size],
                avatar = Avatar.aleatorio(fem, r), carro = carro, teste = true))
        }
        salvar()
    }

    fun apagarTeste() {
        val ids = pessoas.filter { it.teste }.map { it.id }.toSet()
        pessoas.removeAll { it.teste }
        visitas.removeAll { it.pid in ids }
        salvar()
    }

    // ---------- arquivo ----------
    fun salvar() {
        val f = arquivo ?: return
        val j = JSONObject()
        j.put("versao", 1)
        j.put("porteiro", porteiro)
        j.put("controlador", avJson(controlador))
        j.put("pessoas", JSONArray().apply { pessoas.forEach { put(pjson(it)) } })
        j.put("visitas", JSONArray().apply { visitas.forEach { put(vjson(it)) } })
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(j.toString())
        if (!tmp.renameTo(f)) { f.writeText(j.toString()); tmp.delete() }
    }

    private fun carregar() {
        val f = arquivo ?: return
        if (!f.exists()) return
        try {
            val j = JSONObject(f.readText())
            porteiro = j.optString("porteiro", porteiro)
            j.optJSONObject("controlador")?.let { if (it.optInt("v") >= 3) controlador = avDe(it) }
            val ps = j.optJSONArray("pessoas") ?: JSONArray()
            for (i in 0 until ps.length()) pessoa(ps.getJSONObject(i))?.let { pessoas.add(it) }
            val vs = j.optJSONArray("visitas") ?: JSONArray()
            for (i in 0 until vs.length()) visita(vs.getJSONObject(i))?.let { visitas.add(it) }
        } catch (e: Exception) {
            // arquivo estragado: guarda uma cópia e começa vazio
            f.copyTo(File(f.parentFile, f.name + ".erro"), overwrite = true)
        }
    }

    private fun pjson(p: Pessoa) = JSONObject().apply {
        put("id", p.id); put("nome", p.nome); put("tipo", p.tipo); put("setor", p.setor); put("teste", p.teste)
        put("avatar", avJson(p.avatar))
        p.carro?.let { c -> put("carro", JSONObject().apply { put("placa", c.placa); put("modelo", c.modelo); put("cor", c.cor); put("tipo", c.tipo) }) }
    }

    private fun pessoa(o: JSONObject): Pessoa? {
        val nome = o.optString("nome").trim()
        if (nome.isEmpty()) return null
        val a = o.optJSONObject("avatar")
        // bonecos da versões antigas (v1, v2) são refeitos a partir do nome
        val av = if (a == null || a.optInt("v") < 3) Avatar.doNome(nome, a?.optBoolean("fem") ?: false) else avDe(a)
        val c = o.optJSONObject("carro")?.let { Carro(it.optString("placa"), it.optString("modelo"), it.optString("cor"), it.optString("tipo", "carro")) }
        return Pessoa(id = o.optString("id", UUID.randomUUID().toString()), nome = nome, tipo = o.optString("tipo", "funcionario"),
            setor = o.optString("setor"), avatar = av, carro = c, teste = o.optBoolean("teste"))
    }

    private fun avJson(a: Avatar) = JSONObject().apply {
        put("v", 3); put("fem", a.fem); put("pele", a.pele); put("cabelo", a.cabelo); put("corCabelo", a.corCabelo)
        put("baixo", a.baixo); put("corBaixo", a.corBaixo); put("corPe", a.corPe); put("casaco", a.casaco); put("corCasaco", a.corCasaco)
    }

    private fun avDe(a: JSONObject) = Avatar(
        fem = a.optBoolean("fem"), pele = a.optInt("pele", 1), cabelo = a.optString("cabelo", "curto_liso"),
        corCabelo = a.optInt("corCabelo"), baixo = a.optString("baixo", "calca"), corBaixo = a.optInt("corBaixo"),
        corPe = a.optInt("corPe"), casaco = a.optString("casaco"), corCasaco = a.optInt("corCasaco"),
    )

    private fun vjson(v: Visita) = JSONObject().apply {
        put("id", v.id); put("pid", v.pid); put("nome", v.nome); put("entrada", v.entrada)
        if (v.saida != null) put("saida", v.saida)
        put("deCarro", v.deCarro); put("placa", v.placa); put("por", v.por); put("motorista", v.motorista); put("saiuCom", v.saiuCom)
    }

    private fun visita(o: JSONObject): Visita? {
        if (!o.has("entrada")) return null
        return Visita(id = o.optString("id"), pid = o.optString("pid"), nome = o.optString("nome"), entrada = o.getLong("entrada"),
            saida = if (o.has("saida")) o.getLong("saida") else null, deCarro = o.optBoolean("deCarro"),
            placa = o.optString("placa"), por = o.optString("por"), motorista = o.optString("motorista"), saiuCom = o.optString("saiuCom"))
    }

    companion object {
        fun abrir(ctx: Context) = Repo(File(ctx.filesDir, "portaria-nativo.json"))
    }
}
