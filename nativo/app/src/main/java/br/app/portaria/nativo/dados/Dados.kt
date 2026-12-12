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

data class Carro(val placa: String, val modelo: String, val cor: String, val moto: Boolean = false)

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
)

fun inicioDoDia(t: Long = System.currentTimeMillis()): Long = Calendar.getInstance().apply {
    timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Todos os dados do app. Salva num arquivo JSON dentro do app. */
class Repo(private val arquivo: File?) {
    val pessoas = mutableStateListOf<Pessoa>()
    val visitas = mutableStateListOf<Visita>()
    var porteiro by mutableStateOf("Porteiro de teste")
    /** false = tocou na pessoa, ela já entra (sem perguntar). */
    var confirmarEntrada by mutableStateOf(true)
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

    fun pessoa(id: String) = pessoas.firstOrNull { it.id == id }

    fun entrar(p: Pessoa, deCarro: Boolean = false): Visita? {
        if (estaDentro(p.id)) return null
        val v = Visita(pid = p.id, nome = p.nome, entrada = agora(), deCarro = deCarro, placa = if (deCarro) p.carro?.placa ?: "" else "", por = porteiro)
        visitas.add(v); salvar(); return v
    }

    fun sair(pid: String): Visita? {
        val i = visitas.indexOfFirst { it.pid == pid && it.saida == null && it.entrada >= inicioDoDia(agora()) }
        if (i < 0) return null
        val v = visitas[i].copy(saida = agora())
        visitas[i] = v; salvar(); return v
    }

    fun desfazer(v: Visita, eraEntrada: Boolean) {
        val i = visitas.indexOfFirst { it.id == v.id }
        if (i < 0) return
        if (eraEntrada) visitas.removeAt(i) else visitas[i] = visitas[i].copy(saida = null)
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
            "Marta Silva" to true, "Nelson Cruz" to false, "Olga Reis" to true, "Pedro Ramos" to false,
            "Rita Campos" to true, "Sérgio Leal" to false, "Tânia Lopes" to true, "Vitor Hugo" to false,
        )
        val setores = listOf("Locação", "Oficina", "Expedição", "Financeiro", "Manutenção")
        for ((i, par) in nomes.withIndex()) {
            val (n, fem) = par
            if (nomeExiste(n)) continue
            val carro = when (i % 5) {
                1 -> Carro(placa = "TST${i % 10}A${10 + i}", modelo = listOf("Gol", "Onix", "HB20", "Strada")[i % 4], cor = listOf("Prata", "Azul", "Vermelho", "Branco", "Verde")[i % 5 + (i / 5) % 4 % 5])
                3 -> if (i % 2 == 1) Carro(placa = "MTO${i % 10}B${10 + i}", modelo = "CG 160", cor = listOf("Preta", "Vermelha")[i % 2], moto = true) else null
                else -> null
            }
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
        j.put("confirmarEntrada", confirmarEntrada)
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
            confirmarEntrada = j.optBoolean("confirmarEntrada", true)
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
        put("avatar", JSONObject().apply {
            val a = p.avatar
            put("v", 2); put("fem", a.fem); put("pele", a.pele); put("cabelo", a.cabelo); put("corCabelo", a.corCabelo)
            put("olho", a.olho); put("camisa", a.camisa); put("corCamisa", a.corCamisa); put("corCalca", a.corCalca); put("saia", a.saia)
        })
        p.carro?.let { c -> put("carro", JSONObject().apply { put("placa", c.placa); put("modelo", c.modelo); put("cor", c.cor); put("moto", c.moto) }) }
    }

    private fun pessoa(o: JSONObject): Pessoa? {
        val nome = o.optString("nome").trim()
        if (nome.isEmpty()) return null
        val a = o.optJSONObject("avatar")
        // bonecos da versão antiga (v1) são refeitos a partir do nome
        val av = if (a == null || a.optInt("v") < 2) Avatar.doNome(nome, a?.optBoolean("fem") ?: false) else Avatar(
            fem = a.optBoolean("fem"), pele = a.optInt("pele", 2), cabelo = a.optString("cabelo", "parted"),
            corCabelo = a.optInt("corCabelo"), olho = a.optInt("olho"), camisa = a.optString("camisa", "polo"),
            corCamisa = a.optInt("corCamisa", 4), corCalca = a.optInt("corCalca", 5), saia = a.optBoolean("saia"),
        )
        val c = o.optJSONObject("carro")?.let { Carro(it.optString("placa"), it.optString("modelo"), it.optString("cor"), it.optBoolean("moto")) }
        return Pessoa(id = o.optString("id", UUID.randomUUID().toString()), nome = nome, tipo = o.optString("tipo", "funcionario"),
            setor = o.optString("setor"), avatar = av, carro = c, teste = o.optBoolean("teste"))
    }

    private fun vjson(v: Visita) = JSONObject().apply {
        put("id", v.id); put("pid", v.pid); put("nome", v.nome); put("entrada", v.entrada)
        if (v.saida != null) put("saida", v.saida)
        put("deCarro", v.deCarro); put("placa", v.placa); put("por", v.por)
    }

    private fun visita(o: JSONObject): Visita? {
        if (!o.has("entrada")) return null
        return Visita(id = o.optString("id"), pid = o.optString("pid"), nome = o.optString("nome"), entrada = o.getLong("entrada"),
            saida = if (o.has("saida")) o.getLong("saida") else null, deCarro = o.optBoolean("deCarro"),
            placa = o.optString("placa"), por = o.optString("por"))
    }

    companion object {
        fun abrir(ctx: Context) = Repo(File(ctx.filesDir, "portaria-nativo.json"))
    }
}
