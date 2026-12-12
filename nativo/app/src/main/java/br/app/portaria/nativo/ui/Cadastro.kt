package br.app.portaria.nativo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.dados.Carro
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.pixel.Anim
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Boneco
import br.app.portaria.nativo.pixel.Paletas
import kotlinx.coroutines.delay

private fun limpaNome(s: String) = s.trim().replace(Regex("\\s+"), " ")
private fun placaOk(p: String) = Regex("^[A-Z]{3}[0-9][A-Z0-9][0-9]{2}$").matches(p)

/** O boneco andando, girando devagar pelas 4 direções. */
@Composable
fun BonecoGrande(av: Avatar, modifier: Modifier, animar: Boolean = true) {
    var q by remember { mutableIntStateOf(0) }
    if (animar) LaunchedEffect(av) { while (true) { delay(110); q++ } }
    val dir = listOf(2, 3, 0, 1)[(q / 36) % 4]
    val img = remember(av, q) { Boneco.quadro(av, Anim.ANDA, dir, 1 + q % 8).bitmap() }
    Box(modifier.background(Color(0xFFE9E3D6)), contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            drawRect(Color(0xFFD8CFBC)); drawRect(Color(0xFFC2B59C), Offset(0f, 0f), Size(size.width, 3.dp.toPx()))
        }
        PixelImg(img, Modifier.fillMaxSize().padding(bottom = 4.dp))
    }
}

@Composable
private fun Rotulo(t: String) = Text(t, style = txt(10, Cor.cinza), modifier = Modifier.padding(top = 10.dp, bottom = 5.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cores(lista: List<IntArray>, sel: Int, onSel: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lista.indices.forEach { i ->
            Box(Modifier.size(36.dp).slot(i == sel).clickable { onSel(i) }.padding(6.dp).background(Color(Paletas.amostra(lista, i))))
        }
    }
}

/** Peças do boneco: cabelo, cores, pele, olhos, roupa. Com [acessorios], também chapéu, óculos e barba. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PecasBoneco(av: Avatar, acessorios: Boolean = false, onAv: (Avatar) -> Unit) {
    Rotulo("CABELO")
    val ordem = if (av.fem) Avatar.CABELOS_F + Avatar.CABELOS_M else Avatar.CABELOS_M + Avatar.CABELOS_F
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((c, n) in ordem) Chip(n, av.cabelo == c) { onAv(av.copy(cabelo = c)) }
    }
    Rotulo("COR DO CABELO"); Cores(Paletas.cabelo, av.corCabelo) { onAv(av.copy(corCabelo = it)) }
    Rotulo("PELE"); Cores(Paletas.pele, av.pele) { onAv(av.copy(pele = it)) }
    Rotulo("OLHOS"); Cores(Paletas.olho, av.olho) { onAv(av.copy(olho = it)) }
    Rotulo("CAMISA")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((c, n) in Avatar.CAMISAS) Chip(n, av.camisa == c) { onAv(av.copy(camisa = c)) }
    }
    Rotulo("COR DA CAMISA"); Cores(Paletas.roupa, av.corCamisa) { onAv(av.copy(corCamisa = it)) }
    Rotulo("CALÇA OU SAIA")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip("Calça", !av.saia) { onAv(av.copy(saia = false)) }
        Chip("Saia", av.saia) { onAv(av.copy(saia = true)) }
    }
    Rotulo("COR DA CALÇA / SAIA"); Cores(Paletas.roupa, av.corCalca) { onAv(av.copy(corCalca = it)) }
    if (acessorios) {
        Rotulo("CHAPÉU")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((c, n) in Avatar.CHAPEUS) Chip(n, av.chapeu == c, Modifier.testTag("chapeu_$c")) { onAv(av.copy(chapeu = c)) }
        }
        Rotulo("ÓCULOS")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((c, n) in Avatar.OCULOS) Chip(n, av.oculos == c, Modifier.testTag("oculos_$c")) { onAv(av.copy(oculos = c)) }
        }
        Rotulo("BARBA")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((c, n) in Avatar.BARBAS) Chip(n, av.barba == c, Modifier.testTag("barba_$c")) { onAv(av.copy(barba = c)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Cadastro(repo: Repo, id: String?, onFechar: (String?) -> Unit, animar: Boolean = true) {
    val velho = id?.let { repo.pessoa(it) }
    var nome by remember { mutableStateOf(velho?.nome ?: "") }
    var tipo by remember { mutableStateOf(velho?.tipo ?: "funcionario") }
    var setor by remember { mutableStateOf(velho?.setor ?: "") }
    var av by remember { mutableStateOf(velho?.avatar ?: Avatar.aleatorio(false)) }
    var manual by remember { mutableStateOf(false) }
    var temCarro by remember { mutableStateOf(velho?.carro != null) }
    var ehMoto by remember { mutableStateOf(velho?.carro?.moto == true) }
    var placa by remember { mutableStateOf(velho?.carro?.placa ?: "") }
    var modelo by remember { mutableStateOf(velho?.carro?.modelo ?: "") }
    var corCarro by remember { mutableStateOf(velho?.carro?.cor ?: "") }
    var erro by remember { mutableStateOf<String?>(null) }
    var apagar by remember { mutableStateOf(false) }
    Paletas.carrega()

    Column(Modifier.fillMaxSize().background(Cor.fundo).systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (velho == null) "NOVO CADASTRO" else "EDITAR CADASTRO", style = txt(19, bold = true), modifier = Modifier.weight(1f))
            Text("✕", style = txt(22), modifier = Modifier.clickableSemEfeito { onFechar(null) }.padding(8.dp))
        }
        Text("Funcionário, visitante, entrevista ou teste", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(10.dp))

        // ---- boneco ----
        Row(Modifier.fillMaxWidth().painelFerro().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(130.dp, 160.dp).slot().padding(3.dp)) { BonecoGrande(av, Modifier.fillMaxSize(), animar) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("BONECO", style = txt(14, bold = true))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Homem", !av.fem) { if (av.fem) av = Avatar.aleatorio(false) }
                    Chip("Mulher", av.fem) { if (!av.fem) av = Avatar.aleatorio(true) }
                }
                BotaoCinza("ALEATÓRIO", Modifier.fillMaxWidth(), tamanho = 12) { av = Avatar.aleatorio(av.fem) }
                Botao(if (manual) "PRONTO" else "MONTAR", Modifier.fillMaxWidth(), tamanho = 12) { manual = !manual }
            }
        }

        if (manual) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().painelFerro().padding(14.dp)) { PecasBoneco(av) { av = it } }
        }

        // ---- dados ----
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().painelFerro().padding(14.dp)) {
            Rotulo("NOME")
            Campo(nome, { nome = it.take(40); erro = null }, "Nome e sobrenome", Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Chip("Funcionário", tipo == "funcionario") { tipo = "funcionario" }
                Chip("Visitante", tipo == "visitante") { tipo = "visitante" }
            }
            Rotulo(if (tipo == "visitante") "EMPRESA OU MOTIVO" else "SETOR")
            Campo(setor, { setor = it.take(40) }, if (tipo == "visitante") "Ex.: entrevista" else "Ex.: Oficina", Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VEÍCULO", style = txt(14, bold = true), modifier = Modifier.weight(1f))
                Chip("Não tem", !temCarro) { temCarro = false }
                Spacer(Modifier.width(6.dp))
                Chip("Carro", temCarro && !ehMoto) { temCarro = true; ehMoto = false }
                Spacer(Modifier.width(6.dp))
                Chip("Moto", temCarro && ehMoto) { temCarro = true; ehMoto = true }
            }
            if (temCarro) {
                Spacer(Modifier.height(8.dp))
                Campo(placa, { placa = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(7); erro = null }, "Placa (opcional)", Modifier.fillMaxWidth(), maiusculas = true)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Campo(modelo, { modelo = it.take(30) }, if (ehMoto) "Modelo (ex.: CG 160)" else "Modelo", Modifier.weight(1f))
                    Campo(corCarro, { corCarro = it.take(20) }, "Cor", Modifier.weight(1f))
                }
            }
        }

        erro?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = txt(13, Cor.erro, bold = true))
        }
        Spacer(Modifier.height(14.dp))
        Botao("SALVAR", Modifier.fillMaxWidth(), tamanho = 17) {
            val n = limpaNome(nome)
            val pl = placa.trim().uppercase()
            erro = when {
                n.count { it.isLetter() } < 2 -> "Escreva o nome."
                repo.nomeExiste(n, velho?.id) -> "Já tem alguém com esse nome."
                temCarro && pl.isNotEmpty() && !placaOk(pl) -> "Placa inválida. Use o formato ABC1D23 ou deixe em branco."
                temCarro && repo.placaExiste(pl, velho?.id) -> "Essa placa já está cadastrada."
                else -> null
            }
            if (erro != null) return@Botao
            val p = Pessoa(
                id = velho?.id ?: java.util.UUID.randomUUID().toString(), nome = n, tipo = tipo, setor = setor.trim(), avatar = av,
                carro = if (temCarro) Carro(pl, modelo.trim(), corCarro.trim(), if (ehMoto) "moto" else "carro") else null, teste = velho?.teste ?: false,
            )
            repo.salvarPessoa(p)
            onFechar(if (velho == null) "${n.substringBefore(' ')} cadastrado" else "Cadastro atualizado")
        }
        if (velho != null) {
            Spacer(Modifier.height(10.dp))
            BotaoVermelho(if (apagar) "TOQUE DE NOVO PARA APAGAR" else "APAGAR CADASTRO" + if (velho.carro != null) " E " + velho.carro.nome.uppercase() else "",
                Modifier.fillMaxWidth(), tamanho = 12) {
                if (!apagar) { apagar = true; return@BotaoVermelho }
                repo.apagarPessoa(velho.id); onFechar("Cadastro apagado")
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}
