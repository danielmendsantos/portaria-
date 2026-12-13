package br.app.portaria.nativo.dados

import java.text.Normalizer

/** Acha nomes de pessoas no texto lido de uma foto (lista, folha de ponto, crachás...). */
object Nomes {
    private val IGNORA = setOf(
        "nome", "nomes", "lista", "funcionario", "funcionarios", "funcionaria", "setor", "data", "assinatura", "entrada", "saida",
        "horario", "hora", "cargo", "matricula", "rg", "cpf", "telefone", "turno", "empresa", "visitante", "visitantes", "total",
        "pagina", "obs", "observacao", "observacoes", "controle", "acesso", "portaria", "nas", "locacao", "maquinas", "ferramentas",
        "segunda", "terca", "quarta", "quinta", "sexta", "sabado", "domingo", "manha", "tarde", "noite",
    )
    private val LIGA = setOf("da", "de", "do", "das", "dos", "e")

    private fun sem(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

    /** "MARIA DA SILVA" → "Maria da Silva". */
    fun bonito(s: String) = s.trim().split(Regex("\\s+")).joinToString(" ") { w ->
        val l = w.lowercase()
        if (l in LIGA) l else l.replaceFirstChar { it.uppercase() }
    }

    /** Um nome por linha do texto; tira números, pontuação e cabeçalhos. */
    fun extrai(texto: String): List<String> {
        val out = LinkedHashMap<String, String>()
        for (bruta in texto.lines()) {
            // "1. João Silva - Oficina" → "João Silva"
            var s = bruta.replace(Regex("^[\\s\\d.)\\-–•*|:]+"), "")
            s = s.split(Regex("\\s[-–|:]\\s|\\t|\\s{3,}")).first()
            s = s.replace(Regex("[^\\p{L}\\s'’]"), " ").replace(Regex("\\s+"), " ").trim()
            if (s.length < 3 || s.length > 45) continue
            val ps = s.split(' ')
            if (ps.size > 6) continue
            val sig = ps.filter { sem(it) !in LIGA }
            if (sig.isEmpty() || sig.any { it.length < 2 }) continue
            if (sig.all { sem(it) in IGNORA }) continue
            if (sem(sig.first()) in IGNORA) continue
            val n = bonito(s)
            out.putIfAbsent(sem(n), n)
        }
        return out.values.toList()
    }

    private val FEM_EXCECAO = setOf("luca", "joshua", "nikita", "andrea", "jonatha", "ilda", "garcia")
    private val FEM = setOf("raquel", "isabel", "ester", "beatriz", "ingrid", "carmen", "ruth", "rute", "miriam", "lis", "liz", "thais", "tais",
        "ines", "luz", "nicole", "alice", "gabrielle", "aline", "jaqueline", "michele", "simone", "daniele", "danielle", "caroline", "suellen",
        "kelly", "evelyn", "madalena", "irene", "denise", "elaine", "rose", "solange", "vivian", "yasmin", "jasmin", "geane", "joice", "cleide")

    /** Adivinha pelo primeiro nome se é mulher (só para o boneco; dá para trocar depois). */
    fun mulher(nome: String): Boolean {
        val p = sem(nome.trim().split(' ').firstOrNull() ?: return false)
        if (p in FEM) return true
        if (p in FEM_EXCECAO) return false
        return p.endsWith("a") || p.endsWith("ele") || p.endsWith("iane") || p.endsWith("ene")
    }
}
