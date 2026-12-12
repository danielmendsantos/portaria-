package br.app.portaria.nativo.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.dados.Visita
import br.app.portaria.nativo.pixel.Arte
import br.app.portaria.nativo.pixel.Carros
import br.app.portaria.nativo.pixel.Cena
import br.app.portaria.nativo.pixel.Dentro
import br.app.portaria.nativo.pixel.Escritorio
import br.app.portaria.nativo.pixel.Fila
import br.app.portaria.nativo.pixel.Galpao
import br.app.portaria.nativo.pixel.DentroG
import br.app.portaria.nativo.pixel.Portao
import br.app.portaria.nativo.pixel.Saida
import br.app.portaria.nativo.pixel.Tela
import br.app.portaria.nativo.pixel.minutoAgora
import kotlinx.coroutines.delay
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Aba { INICIO, ENTRADA, SAIDA }

private val hm = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
fun hora(t: Long): String = hm.format(Date(t))
fun dobra(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

class Aviso(val texto: String, val desfazer: (() -> Unit)?, val tipo: Int = 0) // 0 info, 1 entrou, 2 saiu

@Composable
fun App(repo: Repo, minutoFixo: Int? = null, animar: Boolean = true) {
    val portao = remember { Portao() }
    val galpao = remember { Galpao() }
    val portaoSaida = remember { Portao(semente = 9, saida = true) }
    var aba by remember { mutableStateOf(Aba.INICIO) }
    var editar by remember { mutableStateOf<String?>(null) } // id da pessoa ou "" para nova
    var config by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<Aviso?>(null) }
    var avisoN by remember { mutableIntStateOf(0) }
    var tocado by remember { mutableStateOf<Pessoa?>(null) }
    var tocadoSaida by remember { mutableStateOf<Pessoa?>(null) }
    var vendo by remember { mutableStateOf<Pessoa?>(null) }
    var listaSaiu by remember { mutableStateOf(false) }

    val dentro = repo.dentro().sortedBy { it.entrada }
    val dentroIds = dentro.map { it.pid }.toSet()
    val saiu = repo.saidasHoje()
    val saiuIds = saiu.map { it.pid }.toSet()
    // quem já saiu hoje não volta para a fila de entrada (só no dia seguinte)
    val fora = repo.pessoas.filter { it.id !in dentroIds && it.id !in saiuIds }.sortedBy { dobra(it.nome) }
    val pessoasDentro = dentro.mapNotNull { repo.pessoa(it.pid) }

    fun corDe(p: Pessoa?) = Carros.cor(p?.carro?.cor, p?.id ?: "")
    fun tipoV(p: Pessoa) = p.carro?.let { c -> if (c.moto) "moto" else "carro" }
    portao.sync(fora.map { Fila(it.id, it.nome, it.avatar, tipoV(it), corDe(it)) })
    galpao.sync(dentro.mapNotNull { v -> repo.pessoa(v.pid)?.let { DentroG(it.id, it.nome, it.avatar, if (v.deCarro) tipoV(it) else null) } })
    portaoSaida.sync(dentro.mapNotNull { v -> repo.pessoa(v.pid)?.let { Fila(it.id, it.nome, it.avatar, if (v.deCarro) tipoV(it) else null, corDe(it)) } }
        .sortedBy { dobra(it.nome) })

    // as três cenas andam juntas (mesmo a que não está na tela)
    var quadro by remember { mutableLongStateOf(0L) }
    if (animar) LaunchedEffect(Unit) {
        var ultimo = 0L
        while (true) withFrameNanos { n ->
            if (ultimo == 0L || n - ultimo > 45_000_000L) {   // ~20 quadros por segundo
                if (ultimo != 0L) {
                    val dt = ((n - ultimo) / 1e9f).coerceAtMost(0.12f)
                    portao.passo(dt); galpao.passo(dt); portaoSaida.passo(dt)
                }
                ultimo = n; quadro = n
            }
        }
    } else remember { repeat(40) { portao.passo(0.1f); galpao.passo(0.1f); portaoSaida.passo(0.1f) }; 0 }

    fun avisa(t: String, tipo: Int, d: (() -> Unit)?) { aviso = Aviso(t, d, tipo); avisoN++ }
    fun nome1(n: String) = n.substringBefore(' ')

    fun entrarAPe(p: Pessoa) {
        val v = repo.entrar(p, false) ?: return
        portao.entraAPe(p.id)
        avisa("${nome1(p.nome)} entrou", 1) { repo.desfazer(v, true) }
    }

    fun entrarDeVeiculo(p: Pessoa, caronas: List<Pessoa>) {
        val v = repo.entrar(p, true) ?: return
        val vs = caronas.mapNotNull { repo.entrar(it, false) }
        val moto = p.carro?.moto == true
        portao.entraDeVeiculo(p.id, if (moto) "moto" else "carro", corDe(p), caronas.map { it.id })
        val extra = if (caronas.isEmpty()) "" else " com " + caronas.joinToString(", ") { nome1(it.nome) }
        avisa("${nome1(p.nome)} entrou de ${if (moto) "moto" else "carro"}$extra", 1) { (vs + v).forEach { repo.desfazer(it, true) } }
    }

    fun sairAPe(p: Pessoa) {
        portaoSaida.entraAPe(p.id)
        val s = repo.sair(p.id) ?: return
        avisa("${nome1(p.nome)} saiu", 2) { repo.desfazer(s, false) }
    }

    fun sairDeVeiculo(p: Pessoa, caronas: List<Pessoa>) {
        val moto = p.carro?.moto == true
        portaoSaida.entraDeVeiculo(p.id, if (moto) "moto" else "carro", corDe(p), caronas.map { it.id })
        val s = repo.sair(p.id) ?: return
        val ss = caronas.mapNotNull { repo.sair(it.id) }
        val extra = if (caronas.isEmpty()) "" else " com " + caronas.joinToString(", ") { nome1(it.nome) }
        avisa("${nome1(p.nome)} saiu de ${if (moto) "moto" else "carro"}$extra", 2) { (ss + s).forEach { repo.desfazer(it, false) } }
    }

    fun veioDeVeiculo(p: Pessoa) = dentro.any { it.pid == p.id && it.deCarro } && p.carro != null

    if (editar != null) {
        BackHandler { editar = null }
        Cadastro(repo, editar!!.ifEmpty { null }, onFechar = { msg -> editar = null; if (msg != null) avisa(msg, 0, null) })
        return
    }
    if (aba != Aba.INICIO) BackHandler { aba = Aba.INICIO }

    Box(Modifier.fillMaxSize().background(Oliva.fundo).systemBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (aba) {
                    Aba.INICIO -> PortaoView(portao, { quadro }, minutoFixo, Modifier.fillMaxSize(),
                        onToque = { id ->
                            repo.pessoa(id)?.let { p ->
                                when {
                                    repo.confirmarEntrada -> tocado = p
                                    p.carro != null -> entrarDeVeiculo(p, emptyList())
                                    else -> entrarAPe(p)
                                }
                            }
                        },
                        onSegurar = { id -> editar = id })
                    Aba.ENTRADA -> PortaoView(galpao, { quadro }, minutoFixo, Modifier.fillMaxSize(),
                        onToque = { id -> vendo = repo.pessoa(id) }, onSegurar = { id -> editar = id })
                    Aba.SAIDA -> PortaoView(portaoSaida, { quadro }, minutoFixo, Modifier.fillMaxSize(),
                        onToque = { id ->
                            repo.pessoa(id)?.let { p ->
                                when {
                                    repo.confirmarEntrada -> tocadoSaida = p
                                    veioDeVeiculo(p) -> sairDeVeiculo(p, emptyList())
                                    else -> sairAPe(p)
                                }
                            }
                        },
                        onSegurar = { id -> editar = id })
                }
                val meio = when (aba) {
                    Aba.INICIO -> null
                    Aba.ENTRADA -> "Lá dentro: ${dentro.size}"
                    Aba.SAIDA -> "Saíram hoje: ${saiu.size}"
                }
                TopoPortao(minutoFixo, meio, Modifier.align(Alignment.TopCenter), onCadastrar = { editar = "" }, onAjustes = { config = true },
                    onMeio = if (aba == Aba.SAIDA && saiu.isNotEmpty()) ({ listaSaiu = true }) else null)
                @Composable
                fun Vazio(t: String) = Box(Modifier.align(Alignment.BottomCenter).padding(24.dp)
                    .caixaPixel(Oliva.painel, Oliva.luz, Color(0xFF241F18)).padding(14.dp)) { Text(t, style = ptxt(16)) }
                when (aba) {
                    Aba.INICIO -> if (repo.pessoas.isEmpty()) Column(Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth()
                        .caixaPixel(Oliva.painel, Oliva.luz, Color(0xFF241F18)).padding(14.dp)) {
                        Text("Ninguém cadastrado ainda.", style = ptxt(17))
                        Text("Toque em + para cadastrar ou carregue os dados de teste.", style = ptxt(13, Oliva.texto2), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                        BotaoPixel("Carregar dados de teste", Modifier.fillMaxWidth(), tamanho = 15) { repo.carregarTeste() }
                    } else if (fora.isEmpty() && !portao.ocupado) Vazio(if (saiu.isNotEmpty() && dentro.isEmpty()) "Todo mundo já foi embora hoje." else "Todo mundo já entrou.")
                    Aba.ENTRADA -> if (dentro.isEmpty()) Vazio("Ninguém lá dentro ainda.")
                    Aba.SAIDA -> if (dentro.isEmpty() && !portaoSaida.ocupado) Vazio("Ninguém para sair.")
                }
            }
            MenuPortao(aba, dentro.size) { aba = it }
        }
        AvisoBarra(aviso, avisoN, Modifier.align(Alignment.BottomCenter)) { aviso = null }
    }

    tocado?.let { p ->
        if (repo.estaDentro(p.id)) { tocado = null; return@let }
        DialogoEntrada(p, fora.filter { it.id != p.id }, onFechar = { tocado = null },
            onAPe = { tocado = null; entrarAPe(p) },
            onVeiculo = { cs -> tocado = null; entrarDeVeiculo(p, cs) })
    }
    tocadoSaida?.let { p ->
        if (!repo.estaDentro(p.id)) { tocadoSaida = null; return@let }
        // só sai de carro/moto quem entrou com ele
        val q = if (veioDeVeiculo(p)) p else p.copy(carro = null)
        DialogoEntrada(q, pessoasDentro.filter { it.id != p.id }, onFechar = { tocadoSaida = null },
            onAPe = { tocadoSaida = null; sairAPe(p) },
            onVeiculo = { cs -> tocadoSaida = null; sairDeVeiculo(p, cs) }, saida = true)
    }
    vendo?.let { p ->
        val v = dentro.firstOrNull { it.pid == p.id }
        if (v == null) { vendo = null; return@let }
        JanelaPortao({ vendo = null }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MiniRosto(p, 56)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.nome, style = ptxt(20), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Entrou às ${hora(v.entrada)}" + if (v.deCarro) " de ${if (p.carro?.moto == true) "moto" else "carro"}" else " a pé", style = ptxt(14, Oliva.texto2))
                    if (v.deCarro && v.placa.isNotEmpty()) Text("Placa ${v.placa}", style = ptxt(13, Oliva.laranjaLuz))
                }
            }
            Spacer(Modifier.height(16.dp))
            BotaoPixel("Marcar saída", Modifier.fillMaxWidth(), "verde") {
                vendo = null; aba = Aba.SAIDA
                if (repo.confirmarEntrada) tocadoSaida = p else if (veioDeVeiculo(p)) sairDeVeiculo(p, emptyList()) else sairAPe(p)
            }
            Spacer(Modifier.height(8.dp))
            BotaoPixel("Fechar", Modifier.fillMaxWidth(), "cinza") { vendo = null }
        }
    }
    if (listaSaiu) JanelaPortao({ listaSaiu = false }) {
        Text("Saíram hoje", style = ptxt(20))
        Text("Só voltam para a fila amanhã.", style = ptxt(13, Oliva.texto2))
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.height(320.dp)) {
            itemsIndexed(saiu, key = { _, v -> v.id }) { _, v ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    repo.pessoa(v.pid)?.let { MiniRosto(it, 38) }
                    Spacer(Modifier.width(10.dp))
                    Text(v.nome, style = ptxt(16), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${hora(v.entrada)} – ${hora(v.saida ?: 0)}", style = ptxt(14, Oliva.texto2))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        BotaoPixel("Fechar", Modifier.fillMaxWidth(), "cinza") { listaSaiu = false }
    }
    if (config) Config(repo, onFechar = { config = false })
}

@Composable
fun CenaView(cena: Cena, quadro: () -> Long, minutoFixo: Int?, sobre: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    val tela = remember(cena) { Tela(cena.w, cena.h) }
    val bmp = remember(cena) { Bitmap.createBitmap(cena.w, cena.h, Bitmap.Config.ARGB_8888) }
    Box(Modifier.fillMaxWidth().aspectRatio(cena.w / cena.h.toFloat())) {
        Canvas(Modifier.fillMaxSize()) {
            quadro()
            cena.desenha(tela, minutoFixo ?: minutoAgora())
            bmp.setPixels(tela.px, 0, tela.w, 0, 0, tela.w, tela.h)
            drawImage(bmp.asImageBitmap(), dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
        }
        sobre()
    }
}

@Composable
fun AvisoBarra(a: Aviso?, n: Int, modifier: Modifier, onFim: () -> Unit) {
    LaunchedEffect(n) { if (a != null) { delay(4500); onFim() } }
    AnimatedVisibility(a != null, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        val x = a ?: return@AnimatedVisibility
        val marca = when (x.tipo) { 1 -> Color(0xFF6FBF5A); 2 -> Color(0xFFD9604A); else -> Color(0xFFC9A45A) }
        Row(
            Modifier.padding(start = 10.dp, end = 10.dp, bottom = 80.dp).fillMaxWidth()
                .caixaPixel(Color(0xFF1E1A14), Color(0xFF4A4234), Oliva.borda).padding(start = 10.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 6.dp, height = 28.dp).background(marca))
            Spacer(Modifier.width(12.dp))
            Text(x.texto, style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF4ECD8)), modifier = Modifier.weight(1f))
            if (x.desfazer != null) Text("DESFAZER", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8C46A)),
                modifier = Modifier.clickable { x.desfazer?.invoke(); onFim() }.padding(8.dp))
        }
    }
}

@Composable
fun Dialogo(onFechar: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onFechar)
    Box(Modifier.fillMaxSize().background(Color(0xCC0E0D12)).clickable(onClick = onFechar), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(20.dp).fillMaxWidth().painelFerro().clickable(remember { MutableInteractionSource() }, null) {}.padding(20.dp)) { content() }
    }
}

@Composable
private fun Config(repo: Repo, onFechar: () -> Unit) {
    var creditos by remember { mutableStateOf(false) }
    if (creditos) {
        Dialogo({ creditos = false }) {
            Text("CRÉDITOS", style = txt(17, bold = true))
            Spacer(Modifier.height(8.dp))
            val texto = remember { Arte.texto("CREDITOS.txt") }
            Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) { Text(texto, style = txt(9, Cor.creme2)) }
            Spacer(Modifier.height(10.dp))
            BotaoCinza("FECHAR", Modifier.fillMaxWidth()) { creditos = false }
        }
        return
    }
    Dialogo(onFechar) {
        Text("AJUSTES", style = txt(18, bold = true))
        Spacer(Modifier.height(12.dp))
        Text("Nome do controlador de acesso", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(6.dp))
        Campo(repo.porteiro, { repo.porteiro = it.take(40) }, "Seu nome", Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Text("Ao tocar na pessoa", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("Perguntar", repo.confirmarEntrada, Modifier.weight(1f)) { repo.confirmarEntrada = true; repo.salvar() }
            Spacer(Modifier.width(6.dp))
            Chip("Entra direto", !repo.confirmarEntrada, Modifier.weight(1f)) { repo.confirmarEntrada = false; repo.salvar() }
        }
        Text(if (repo.confirmarEntrada) "Aparece a pergunta antes de marcar a entrada." else "Tocou, já entra. Quem tem veículo entra com ele (segure o dedo para editar).",
            style = txt(9, Cor.cinza), modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(14.dp))
        BotaoCinza("CARREGAR DADOS DE TESTE", Modifier.fillMaxWidth(), tamanho = 12) { repo.carregarTeste(); onFechar() }
        Spacer(Modifier.height(8.dp))
        BotaoVermelho("APAGAR DADOS DE TESTE", Modifier.fillMaxWidth(), tamanho = 12) { repo.apagarTeste(); onFechar() }
        Spacer(Modifier.height(8.dp))
        BotaoCinza("CRÉDITOS DA ARTE", Modifier.fillMaxWidth(), tamanho = 12) { creditos = true }
        Spacer(Modifier.height(8.dp))
        Botao("FECHAR", Modifier.fillMaxWidth()) { repo.salvar(); onFechar() }
        Spacer(Modifier.height(10.dp))
        Text("Versão nativa 0.4 · em construção", style = txt(9, Cor.cinza))
    }
}

@Composable
private fun TopoPortao(minutoFixo: Int?, meio: String?, modifier: Modifier, onCadastrar: () -> Unit, onAjustes: () -> Unit, onMeio: (() -> Unit)? = null) {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); agora = System.currentTimeMillis() } }
    val texto = if (minutoFixo != null) "%02d:%02d".format(minutoFixo / 60, minutoFixo % 60) else hora(agora)
    Row(modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun Q(t: String, onClick: () -> Unit) = Box(Modifier.size(44.dp).caixaPixel(Color(0xFF1E1A14), Oliva.luz, Oliva.borda).clickable(onClick = onClick),
            contentAlignment = Alignment.Center) { Text(t, style = ptxt(22)) }
        Q("+", onCadastrar)
        Spacer(Modifier.width(6.dp))
        Q("⚙", onAjustes)
        Spacer(Modifier.weight(1f))
        if (meio != null) {
            Box(Modifier.caixaPixel(Color(0xFF1E1A14), Oliva.luz, Oliva.borda).then(if (onMeio != null) Modifier.clickable(onClick = onMeio) else Modifier)
                .padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(meio + if (onMeio != null) " ›" else "", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Oliva.texto))
            }
            Spacer(Modifier.width(6.dp))
        }
        Box(Modifier.caixaPixel(Color(0xFF1E1A14), Oliva.luz, Oliva.borda).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(texto, style = ptxt(20))
        }
    }
}
