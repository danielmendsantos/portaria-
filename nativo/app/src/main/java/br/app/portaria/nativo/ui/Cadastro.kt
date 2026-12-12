package br.app.portaria.nativo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.dados.Carro
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.pixel.Avatar

private fun limpaNome(s: String) = s.trim().replace(Regex("\\s+"), " ")
private fun placaOk(p: String) = Regex("^[A-Z]{3}[0-9][A-Z0-9][0-9]{2}$").matches(p)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Cadastro(repo: Repo, id: String?, onFechar: (String?) -> Unit) {
    val velho = id?.let { repo.pessoa(it) }
    var nome by remember { mutableStateOf(velho?.nome ?: "") }
    var tipo by remember { mutableStateOf(velho?.tipo ?: "funcionario") }
    var setor by remember { mutableStateOf(velho?.setor ?: "") }
    var av by remember { mutableStateOf(velho?.avatar ?: Avatar.aleatorio(false)) }
    var manual by remember { mutableStateOf(false) }
    var temCarro by remember { mutableStateOf(velho?.carro != null) }
    var placa by remember { mutableStateOf(velho?.carro?.placa ?: "") }
    var modelo by remember { mutableStateOf(velho?.carro?.modelo ?: "") }
    var corCarro by remember { mutableStateOf(velho?.carro?.cor ?: "") }
    var erro by remember { mutableStateOf<String?>(null) }
    var apagar by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Cor.fundo).imePadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (velho == null) "Novo cadastro" else "Editar cadastro", style = txt(24, Cor.amarelo, bold = true), modifier = Modifier.weight(1f))
            Text("✕", style = txt(26), modifier = Modifier.clickableSemEfeito { onFechar(null) }.padding(8.dp))
        }
        Spacer(Modifier.height(10.dp))

        // ---- bonequinho ----
        Row(Modifier.fillMaxWidth().pixelBox(Cor.painel).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(120.dp, 150.dp).background(Color(0xFF8FD3FF), Recorte), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height(28.dp).background(Color(0xFF9AA3AD)))
                Bonequinho(av, Modifier.size(110.dp, 140.dp), andando = true)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bonequinho", style = txt(18, bold = true))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Masculino", !av.fem) { if (av.fem) av = Avatar.aleatorio(false) }
                    Chip("Feminino", av.fem) { if (!av.fem) av = Avatar.aleatorio(true) }
                }
                BotaoPixel("🎲 ALEATÓRIO", Modifier.fillMaxWidth(), cor = Cor.azul, corTexto = Cor.texto) { av = Avatar.aleatorio(av.fem) }
                BotaoPixel(if (manual) "PRONTO" else "✏ MONTAR", Modifier.fillMaxWidth(), cor = Cor.painel2, corTexto = Cor.texto) { manual = !manual }
            }
        }

        if (manual) {
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().pixelBox(Cor.painel).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cabelo", style = txt(15, Cor.texto2))
                val ordem = if (av.fem) Avatar.CABELOS_F + Avatar.CABELOS_M else Avatar.CABELOS_M + Avatar.CABELOS_F
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in ordem) Chip(Avatar.NOME_CABELO[c] ?: c, av.cabelo == c) { av = av.copy(cabelo = c) }
                }
                Text("Cor do cabelo", style = txt(15, Cor.texto2))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Avatar.CORES_CABELO.forEachIndexed { i, (c, _) -> Cor_(hexCor(c), av.corCabelo == i) { av = av.copy(corCabelo = i) } }
                }
                Text("Pele", style = txt(15, Cor.texto2))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Avatar.PELES.forEachIndexed { i, (c, _) -> Cor_(hexCor(c), av.pele == i) { av = av.copy(pele = i) } }
                }
                Text("Roupa", style = txt(15, Cor.texto2))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Avatar.ROUPAS.forEachIndexed { i, (c, _) -> Cor_(hexCor(c), av.roupa == i) { av = av.copy(roupa = i) } }
                }
                if (av.fem) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Calça", !av.saia) { av = av.copy(saia = false) }
                    Chip("Saia", av.saia) { av = av.copy(saia = true) }
                }
            }
        }

        // ---- dados ----
        Spacer(Modifier.height(14.dp))
        Text("Nome", style = txt(15, Cor.texto2))
        Spacer(Modifier.height(4.dp))
        Campo(nome, { nome = it.take(40); erro = null }, "Nome e sobrenome", Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Funcionário", tipo == "funcionario") { tipo = "funcionario" }
            Chip("Visitante", tipo == "visitante") { tipo = "visitante" }
        }
        Spacer(Modifier.height(10.dp))
        Text(if (tipo == "visitante") "Empresa ou motivo" else "Setor", style = txt(15, Cor.texto2))
        Spacer(Modifier.height(4.dp))
        Campo(setor, { setor = it.take(40) }, if (tipo == "visitante") "Ex.: entrega" else "Ex.: Oficina", Modifier.fillMaxWidth())

        // ---- carro ----
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tem carro?", style = txt(18, bold = true), modifier = Modifier.weight(1f))
            Chip("Não", !temCarro) { temCarro = false }
            Spacer(Modifier.width(6.dp))
            Chip("Sim", temCarro) { temCarro = true }
        }
        if (temCarro) {
            Spacer(Modifier.height(8.dp))
            Campo(placa, { placa = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(7); erro = null }, "Placa (ABC1D23)", Modifier.fillMaxWidth(), maiusculas = true)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Campo(modelo, { modelo = it.take(30) }, "Modelo", Modifier.weight(1f))
                Campo(corCarro, { corCarro = it.take(20) }, "Cor", Modifier.weight(1f))
            }
        }

        erro?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = txt(15, Cor.vermelho, bold = true))
        }
        Spacer(Modifier.height(16.dp))
        BotaoPixel("SALVAR", Modifier.fillMaxWidth(), cor = Cor.verde, corTexto = Cor.texto, tamanho = 18) {
            val n = limpaNome(nome)
            val pl = placa.trim().uppercase()
            erro = when {
                n.count { it.isLetter() } < 2 -> "Escreva o nome."
                repo.nomeExiste(n, velho?.id) -> "Já tem alguém com esse nome."
                temCarro && !placaOk(pl) -> "Placa inválida. Use o formato ABC1D23."
                temCarro && repo.placaExiste(pl, velho?.id) -> "Essa placa já está cadastrada."
                else -> null
            }
            if (erro != null) return@BotaoPixel
            val p = Pessoa(
                id = velho?.id ?: java.util.UUID.randomUUID().toString(), nome = n, tipo = tipo, setor = setor.trim(), avatar = av,
                carro = if (temCarro) Carro(pl, modelo.trim(), corCarro.trim()) else null, teste = velho?.teste ?: false,
            )
            repo.salvarPessoa(p)
            onFechar(if (velho == null) "${n.substringBefore(' ')} cadastrado" else "Cadastro atualizado")
        }
        if (velho != null) {
            Spacer(Modifier.height(12.dp))
            BotaoPixel(if (apagar) "TOQUE DE NOVO PARA APAGAR" else "APAGAR CADASTRO" + if (velho.carro != null) " E CARRO" else "",
                Modifier.fillMaxWidth(), cor = Cor.vermelho, corTexto = Cor.texto) {
                if (!apagar) { apagar = true; return@BotaoPixel }
                repo.apagarPessoa(velho.id); onFechar("Cadastro apagado")
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

fun hexCor(s: String) = Color(0xFF000000 or s.removePrefix("#").toLong(16))
