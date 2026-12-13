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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.dados.Visita
import br.app.portaria.nativo.pixel.Arte
import br.app.portaria.nativo.pixel.Clima
import br.app.portaria.nativo.pixel.Som
import br.app.portaria.nativo.dados.Tempo
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Boneco
import br.app.portaria.nativo.pixel.CameraCheia
import br.app.portaria.nativo.pixel.SalaAmpliada
import br.app.portaria.nativo.pixel.Carros
import br.app.portaria.nativo.pixel.Cena
import br.app.portaria.nativo.pixel.Dentro
import br.app.portaria.nativo.pixel.Predio
import br.app.portaria.nativo.pixel.Esperando
import br.app.portaria.nativo.pixel.Guarita
import br.app.portaria.nativo.pixel.Saida
import br.app.portaria.nativo.pixel.Tela
import br.app.portaria.nativo.pixel.minutoAgora
import kotlinx.coroutines.delay
import br.app.portaria.nativo.dados.inicioDoDia
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Aba { INICIO, ENTRADA, SAIDA }

private val hm = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
fun hora(t: Long): String = hm.format(Date(t))
fun dobra(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

class Aviso(val texto: String, val desfazer: (() -> Unit)?)

@Composable
fun App(repo: Repo, minutoFixo: Int? = null, animar: Boolean = true) {
    val guarita = remember { Guarita() }
    val escritorio = remember { Predio() }
    var andar by remember { mutableIntStateOf(0) }
    val saida = remember { Saida() }
    val sala = remember { SalaAmpliada(guarita) }
    val camera = remember { CameraCheia(guarita, escritorio) }
    var salaAberta by remember { mutableStateOf(false) }
    var cameraAberta by remember { mutableStateOf<Int?>(null) }
    var personagem by remember { mutableStateOf(false) }
    var aba by remember { mutableStateOf(Aba.INICIO) }
    var editar by remember { mutableStateOf<String?>(null) } // id da pessoa ou "" para nova
    var config by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<Aviso?>(null) }
    var avisoN by remember { mutableIntStateOf(0) }
    var perguntaCarro by remember { mutableStateOf<Pessoa?>(null) }
    var caronaEntrada by remember { mutableStateOf<Pessoa?>(null) }   // motorista escolhendo quem veio junto
    var caronaSaida by remember { mutableStateOf<Visita?>(null) }     // motorista escolhendo quem sai junto
    val saindo = remember { mutableStateMapOf<String, Saindo>() }
    var ladoSaida by remember { mutableStateOf(false) }      // indo embora, ainda dentro do prédio

    var pdfAberto by remember { mutableStateOf<java.io.File?>(null) }
    var relatorio by remember { mutableStateOf(false) }
    var fotoNomes by remember { mutableStateOf(false) }
    var verAlertas by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // o tempo de verdade: pede a localização uma vez e atualiza a cada 10 minutos (chuva agora + alertas oficiais)
    val pedeLocal = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { }
    // som: só a cena que está na tela faz barulho
    if (animar) remember { SomAndroid(ctx).also { Som.tocador = it } }
    val vida = androidx.compose.ui.platform.LocalLifecycleOwner.current
    if (animar) androidx.compose.runtime.DisposableEffect(vida) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            val t = Som.tocador as? SomAndroid
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { t?.fundos(emptyMap()); t?.pausa() }
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) t?.volta()
        }
        vida.lifecycle.addObserver(o)
        onDispose { vida.lifecycle.removeObserver(o); (Som.tocador as? SomAndroid)?.fundos(emptyMap()) }
    }
    if (animar) LaunchedEffect(Unit) {
        if (!Tempo.temLocal(ctx)) try {
            pedeLocal.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
        } catch (e: Exception) {}
        while (true) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { try { Tempo.atualiza(ctx) } catch (e: Exception) {} }
            var n = 0
            while (n < 600 && !Tempo.pedido) { delay(1000); n++ }   // 10 min, ou já se o controlador pediu
            Tempo.pedido = false
        }
    }
    // virou o dia: todo mundo volta para o início (quem não marcou a saída fica sem saída no relatório)
    var dia by remember { mutableLongStateOf(inicioDoDia(repo.agora())) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); dia = inicioDoDia(repo.agora()) } }
    val hojeIds = dia.let { repo.entrouHoje() }
    // quem já entrou hoje não aparece no início (nem depois de sair): volta amanhã
    val fora = repo.pessoas.filter { it.id !in hojeIds }.sortedBy { dobra(it.nome) }
    val dentro = repo.dentro().sortedByDescending { it.entrada }
    val saiu = repo.saidasHoje()

    fun corDe(p: Pessoa?) = Carros.cor(p?.carro?.cor, p?.id ?: "").let { if (p?.carro?.moto == true) "moto:$it" else it }
    fun deQue(p: Pessoa?) = if (p?.carro?.moto == true) "de moto" else "de carro"
    // quem saiu no sistema mas ainda está atravessando o prédio: o carro continua no pátio até ela sair pela porta
    val deCarro = dentro.filter { it.deCarro }.map { it.pid to corDe(repo.pessoa(it.pid)) } +
        saindo.filter { it.value.carro != null }.map { it.key to it.value.carro!! }
    // a mesma saída aparece igual nas duas telas (mesmo lado, mesmas pessoas)
    fun mostraSaida(id: String, s: Saindo) {
        saida.sai(id, s.av, s.carro, s.garupa, s.caronas, s.esquerda)
        guarita.sai(id, s.av, s.carro, s.garupa, s.caronas, s.esquerda)
    }
    guarita.chegou = { escritorio.chegou(it) }
    escritorio.carros = deCarro.map { it.second }
    escritorio.saiu = { id ->
        saindo.remove(id)?.let { s -> mostraSaida(id, s) }
    }
    guarita.visual = repo.controlador
    // a última pessoa do dia saiu (e já foi embora): o controlador apaga a luz da guarita
    guarita.todosSairam = dentro.isEmpty() && saindo.isEmpty() && saiu.isNotEmpty()
    guarita.sync(fora.map { Esperando(it.id, it.avatar, it.carro?.let { _ -> corDe(it) }) }, deCarro)
    escritorio.sync(dentro.mapNotNull { v -> repo.pessoa(v.pid)?.let { Dentro(it.id, it.avatar, it.tipo == "visitante") } })
    saida.sync(deCarro, guarita.rua)

    // as três cenas andam juntas (mesmo a que não está na tela)
    var quadro by remember { mutableLongStateOf(0L) }
    if (animar) LaunchedEffect(Unit) {
        var ultimo = 0L
        while (true) withFrameNanos { n ->
            if (ultimo == 0L || n - ultimo > 45_000_000L) {   // ~20 quadros por segundo
                if (ultimo != 0L) {
                    val dt = ((n - ultimo) / 1e9f).coerceAtMost(0.12f)
                    Clima.passo(dt); guarita.passo(dt); escritorio.passo(dt); saida.passo(dt)
                    // sons de fundo: chuva lá fora, gerador e depósito nos andares
                    val ouv = Som.ouvindo
                    val andarVisto = if (ouv === escritorio) escritorio.andares[escritorio.atual] else null
                    Som.laFora = ouv != null && (ouv !== escritorio || andarVisto?.fora == true)
                    Som.fundos(if (ouv == null) emptyMap() else buildMap {
                        if (Clima.chuva > 0f) put("chuva", if (Som.laFora) .3f + .55f * Clima.chuva else .12f * Clima.chuva)
                        if (andarVisto?.id == "geradores") put("gerador", .75f)
                        if (andarVisto?.id == "deposito") put("deposito", .3f)
                    })
                }
                ultimo = n; quadro = n
            }
        }
    } else remember { repeat(40) { Clima.passo(0.1f); guarita.passo(0.1f); escritorio.passo(0.1f); saida.passo(0.1f) }; 0 }

    fun avisa(t: String, d: (() -> Unit)?) { aviso = Aviso(t, d); avisoN++ }

    fun primeiro(n: String) = n.substringBefore(' ')
    fun comQuem(n: Int) = when (n) { 0 -> ""; 1 -> " com 1 carona"; else -> " com $n caronas" }

    fun entrar(p: Pessoa, deCarro: Boolean, caronas: List<Pessoa> = emptyList()) {
        val v = repo.entrar(p, deCarro) ?: return
        val vs = caronas.mapNotNull { c -> repo.entrar(c, false, motorista = p.id) }
        // só aparecem lá dentro depois que passarem pelo portão e chegarem na porta do prédio
        escritorio.aCaminho.add(p.id); vs.forEach { escritorio.aCaminho.add(it.pid) }
        // quem veio de carona entra junto, dentro do carro (ou na garupa da moto)
        guarita.entra(p.id, p.avatar, if (deCarro) corDe(p) else null, caronas.filter { c -> vs.any { it.pid == c.id } }.map { it.id to it.avatar })
        avisa("${primeiro(p.nome)} entrou" + (if (deCarro) " " + deQue(p) else "") + comQuem(vs.size)) {
            repo.desfazer(v, true); vs.forEach { repo.desfazer(it, true) }
            // a pessoa volta para fora pelo portão (o controlador abre de novo)
            val voltam = caronas.filter { c -> vs.any { it.pid == c.id } }.map { it.id to it.avatar }
            guarita.volta(p.id, p.avatar, if (deCarro) corDe(p) else null, fica = p.carro == null, caronas = voltam)
        }
    }

    fun sair(v: Visita, caronas: List<Visita> = emptyList()) {
        val p = repo.pessoa(v.pid)
        val s = repo.sair(v.pid) ?: return
        val ss = caronas.mapNotNull { c ->
            repo.sair(c.pid, saiuCom = v.pid)   // vai junto, dentro do veículo
        }
        val garupa = if (p?.carro?.moto == true) ss.firstOrNull()?.let { repo.pessoa(it.pid)?.avatar } else null
        if (p != null) {
            // primeiro atravessa o prédio até a porta da frente; depois aparece saindo pelo portão
            // quem vai junto no veículo também aparece saindo do prédio e entrando nele
            val junto = if (v.deCarro) ss.mapNotNull { repo.pessoa(it.pid)?.avatar } else emptyList()
            val sd = Saindo(p.avatar, if (v.deCarro) corDe(p) else null, garupa, junto, ladoSaida.also { ladoSaida = !ladoSaida })
            if (escritorio.temGente(p.id)) saindo[p.id] = sd else mostraSaida(p.id, sd)
        }
        avisa("${primeiro(v.nome)} saiu" + (if (v.deCarro) " " + deQue(p) else "") + comQuem(ss.size)) {
            repo.desfazer(s, false); ss.forEach { repo.desfazer(it, false) }
            saindo.remove(v.pid)
        }
    }
    fun pedeSair(v: Visita) { if (v.deCarro) caronaSaida = v else sair(v) }

    androidx.compose.runtime.SideEffect {
        Som.ouvindo = when {
            fotoNomes || editar != null || relatorio || personagem -> null
            aba == Aba.INICIO -> guarita
            aba == Aba.ENTRADA -> escritorio
            else -> saida
        }
    }
    if (fotoNomes) {
        BackHandler { fotoNomes = false }
        FotoNomes(repo, onFechar = { msg -> fotoNomes = false; if (msg != null) avisa(msg, null) })
        return
    }
    if (editar != null) {
        BackHandler { editar = null }
        Cadastro(repo, editar!!.ifEmpty { null }, onFechar = { msg -> editar = null; if (msg != null) avisa(msg, null) },
            onFoto = { editar = null; fotoNomes = true })
        return
    }
    if (relatorio) {
        BackHandler { if (pdfAberto != null) pdfAberto = null else relatorio = false }
        Box(Modifier.fillMaxSize().background(Cor.fundo).systemBarsPadding()) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("GERAR PDF", style = txt(19, bold = true), modifier = Modifier.weight(1f))
                    Text("✕", style = txt(22), modifier = Modifier.testTag("fechar_relatorio").clickableSemEfeito { relatorio = false }.padding(8.dp))
                }
                TelaRelatorio(repo, Modifier.weight(1f).padding(bottom = 8.dp), onAviso = { avisa(it, null) }, onVer = { pdfAberto = it })
            }
            AvisoBarra(aviso, avisoN, Modifier.align(Alignment.BottomCenter)) { aviso = null }
        }
        pdfAberto?.let { VerPdf(it) { pdfAberto = null } }
        return
    }
    if (personagem) {
        BackHandler { personagem = false }
        Personagem(repo, animar = animar, onFechar = { msg -> personagem = false; if (msg != null) avisa(msg, null) })
        return
    }
    if (cameraAberta != null) BackHandler { cameraAberta = null }
    else if (salaAberta) BackHandler { salaAberta = false }
    else if (aba != Aba.INICIO) BackHandler { aba = Aba.INICIO }

    Box(Modifier.fillMaxSize().background(Cor.fundo).systemBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Topo(repo, minutoFixo)
            FaixaTempo(onAlertas = { verAlertas = true })
            val cam = cameraAberta
            if (aba == Aba.INICIO && cam != null) {
                camera.qual = cam
                TelaCamera(camera, cam, { quadro }, minutoFixo, Modifier.weight(1f),
                    onTroca = { cameraAberta = (cam + it).mod(camera.total) }, onVoltar = { cameraAberta = null })
            } else if (aba == Aba.INICIO && salaAberta) {
                TelaSala(sala, guarita, { quadro }, minutoFixo, Modifier.weight(1f),
                    onCamera = { cameraAberta = it }, onPersonagem = { personagem = true }, onVoltar = { salaAberta = false })
            } else {
            when (aba) {
                Aba.INICIO -> CenaView(guarita, { quadro }, minutoFixo) {
                    Row(Modifier.fillMaxSize().padding(6.dp)) {
                        // a sala inteira é um botão que abre a guarita grande; o selo fica embaixo à direita
                        Box(Modifier.weight(Guarita.SALA.toFloat()).fillMaxHeight().testTag("abrir_sala").clickableSemEfeito { salaAberta = true }) {
                            Box(Modifier.align(Alignment.BottomEnd)) { Selo("GUARITA") }
                        }
                        // embaixo, em cima da rua, para não tapar o logo da NAS no prédio
                        Box(Modifier.weight((Guarita.W - Guarita.SALA).toFloat()).fillMaxHeight().padding(start = 8.dp)) {
                            Box(Modifier.align(Alignment.BottomStart)) { Selo("LÁ FORA · ${fora.size}") }
                        }
                    }
                }
                Aba.ENTRADA -> CenaView(escritorio, { quadro }, minutoFixo) {
                    Box(Modifier.padding(6.dp).align(Alignment.BottomStart)) { Selo("NO QTH · ${dentro.size}") }
                    // troca de andar: as portas fecham e abrem no outro andar
                    fun troca(d: Int) { andar = (andar + d).mod(escritorio.andares.size); escritorio.vaiPara(andar, animar) }
                    Row(Modifier.padding(6.dp).align(Alignment.BottomEnd), verticalAlignment = Alignment.CenterVertically) {
                        Seta("◀", Modifier.testTag("andar_ant")) { troca(-1) }
                        Selo("${andar + 1}/${escritorio.andares.size} · ${escritorio.andares[andar].nome}", Modifier.padding(horizontal = 3.dp))
                        Seta("▶", Modifier.testTag("andar_prox")) { troca(1) }
                    }
                }
                Aba.SAIDA -> CenaView(saida, { quadro }, minutoFixo) { Box(Modifier.padding(6.dp).align(Alignment.BottomStart)) { Selo("SAÍDA") } }
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).painelFerro().padding(12.dp)) {
                when (aba) {
                    Aba.INICIO -> ListaFora(fora, vazio = repo.pessoas.isEmpty(),
                        onEntrar = { p -> if (p.carro != null) perguntaCarro = p else entrar(p, false) },
                        onEditar = { editar = it.id }, onTeste = { repo.carregarTeste() })
                    Aba.ENTRADA -> ListaDentro(repo, dentro, onSair = { pedeSair(it) }, onEditar = { editar = it })
                    Aba.SAIDA -> ListaSaida(repo, dentro, saiu, onSair = { pedeSair(it) })
                }
            }
            }
            Slots(aba, dentro.size, saiu.size, onAba = { aba = it; salaAberta = false; cameraAberta = null }, onCadastrar = { editar = "" }, onAjustes = { config = true })
        }
        AvisoBarra(aviso, avisoN, Modifier.align(Alignment.BottomCenter)) { aviso = null }
    }

    perguntaCarro?.let { p ->
        Dialogo(onFechar = { perguntaCarro = null }) {
            Text("Como ${primeiro(p.nome)} chegou?", style = txt(19, bold = true))
            Spacer(Modifier.height(16.dp))
            BotaoCinza("A PÉ", Modifier.fillMaxWidth()) { perguntaCarro = null; entrar(p, false) }
            Spacer(Modifier.height(10.dp))
            val placa = p.carro?.placa.orEmpty()
            val de = deQue(p).uppercase()
            Botao(if (placa.isEmpty()) de else "$de · $placa", Modifier.fillMaxWidth()) { perguntaCarro = null; caronaEntrada = p }
        }
    }
    caronaEntrada?.let { p ->
        val opcoes = fora.filter { it.id != p.id }
        EscolheCaronas(
            titulo = "Quem veio com ${primeiro(p.nome)}?",
            dica = if (p.carro?.moto == true) "Marque quem veio na garupa (só cabe 1). Pode deixar sem ninguém." else "Marque quem estava no carro. Pode deixar sem ninguém.",
            max = if (p.carro?.moto == true) 1 else 99,
            opcoes = opcoes.map { Opcao(it.id, it.nome, subPessoa(it), it) },
            marcados = emptySet(),
            botao = "ENTRAR",
            onFechar = { caronaEntrada = null },
            onConfirmar = { ids -> caronaEntrada = null; entrar(p, true, opcoes.filter { it.id in ids }) },
        )
    }
    caronaSaida?.let { v ->
        val opcoes = dentro.filter { it.pid != v.pid }
        EscolheCaronas(
            titulo = "Quem vai sair com ${primeiro(v.nome)}?",
            dica = "Já vem marcado quem entrou junto. Desmarque ou marque outras pessoas que estão lá dentro.",
            opcoes = opcoes.map { o -> Opcao(o.pid, o.nome, if (o.motorista == v.pid) "Entrou junto às ${hora(o.entrada)}" else "Entrou às ${hora(o.entrada)}", repo.pessoa(o.pid)) },
            marcados = repo.caronasDe(v.pid).map { it.pid }.toSet().let { m -> if (repo.pessoa(v.pid)?.carro?.moto == true) m.take(1).toSet() else m },
            max = if (repo.pessoa(v.pid)?.carro?.moto == true) 1 else 99,
            botao = "SAIR",
            vermelho = true,
            onFechar = { caronaSaida = null },
            onConfirmar = { ids -> caronaSaida = null; sair(v, opcoes.filter { it.pid in ids }) },
        )
    }
    if (config) Config(repo, onFechar = { config = false }, onPdf = { config = false; relatorio = true })
    if (verAlertas) Alertas { verAlertas = false }
}

/** Quem está indo embora: como vai (a pé, de carro ou de moto com garupa). */
private class Saindo(val av: Avatar, val carro: String?, val garupa: Avatar?, val caronas: List<Avatar>, val esquerda: Boolean)

private val DIAS = listOf("DOM", "SEG", "TER", "QUA", "QUI", "SEX", "SÁB")

@Composable
private fun Topo(repo: Repo, minutoFixo: Int?) {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); agora = System.currentTimeMillis() } }
    val cal = Calendar.getInstance().apply { timeInMillis = agora }
    val min = minutoFixo ?: (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE))
    val retrato = remember(repo.controlador) { Boneco.cabeca(repo.controlador).bitmap() }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelImg(retrato, Modifier.size(52.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("CONTROLADOR DE ACESSO", style = txt(10, Cor.creme2))
            Text(repo.porteiro, style = txt(16, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            // barra do dia (quanto do dia já passou)
            Canvas(Modifier.fillMaxWidth(.9f).height(8.dp)) {
                drawRect(Cor.preto)
                val p = 2.dp.toPx()
                drawRect(Cor.met1, Offset(p, p), Size(size.width - 2 * p, size.height - 2 * p))
                drawRect(Cor.amarelo, Offset(p, p), Size((size.width - 2 * p) * (min / 1440f), size.height - 2 * p))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text("${DIAS[cal.get(Calendar.DAY_OF_WEEK) - 1]} ${cal.get(Calendar.DAY_OF_MONTH)}", style = txt(11, Cor.creme2))
            Text(if (minutoFixo != null) "%02d:%02d".format(min / 60, min % 60) else hora(agora), style = txt(24, bold = true))
        }
    }
}

@Composable
fun CenaView(
    cena: Cena, quadro: () -> Long, minutoFixo: Int?,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(cena.w / cena.h.toFloat()),
    onToque: ((Float, Float) -> Unit)? = null,
    sobre: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val tela = remember(cena) { Tela(cena.w, cena.h) }
    val bmp = remember(cena) { Bitmap.createBitmap(cena.w, cena.h, Bitmap.Config.ARGB_8888) }
    val toque = if (onToque == null) Modifier else Modifier.pointerInput(cena) {
        detectTapGestures { o -> onToque(o.x / size.width * cena.w, o.y / size.height * cena.h) }
    }
    Box(modifier.then(toque)) {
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
private fun Seta(t: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(36.dp, 30.dp).background(Color(0xE62B2D35)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, style = txt(13, Color.White, bold = true))
    }
}

@Composable
fun Selo(texto: String, modifier: Modifier = Modifier) {
    Box(modifier) {
        Box(Modifier.background(Color(0xE62B2D35)).padding(horizontal = 8.dp, vertical = 4.dp)) { Text(texto, style = txt(10, Color.White, bold = true)) }
    }
}

@Composable
private fun Titulo(t: String, s: String) {
    Text(t, style = txt(17, bold = true))
    Text(s, style = txt(10, Cor.cinza), modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Linha(i: Int, p: Pessoa?, nome: String, sub: String, extra: String?, botao: @Composable () -> Unit, onSegurar: (() -> Unit)?, onToque: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).background(if (i % 2 == 0) Cor.linha1 else Cor.linha2)
            .combinedClickable(onClick = { onToque?.invoke() }, onLongClick = onSegurar).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (p != null) Rosto(p.avatar) else Box(Modifier.size(58.dp).slot())
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(nome, style = txt(15, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, style = txt(10, Cor.cinza), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!extra.isNullOrEmpty()) Text(extra, style = txt(10, Cor.ouro), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        botao()
    }
}

private fun extraVisita(repo: Repo, v: Visita): String? {
    fun nome(id: String) = (repo.pessoa(id)?.nome ?: "").substringBefore(' ')
    return when {
        v.deCarro -> ((if (repo.pessoa(v.pid)?.carro?.moto == true) "De moto " else "De carro ") + v.placa).trim()
        v.saida != null && v.saiuCom.isNotEmpty() -> "Saiu de carona com ${nome(v.saiuCom)}"
        v.motorista.isNotEmpty() -> "Veio de carona com ${nome(v.motorista)}"
        else -> null
    }
}

private fun subPessoa(p: Pessoa) =
    if (p.tipo == "visitante") "Visitante" + (if (p.setor.isNotEmpty()) " · ${p.setor}" else "")
    else (if (p.avatar.fem) "Funcionária" else "Funcionário") + (if (p.setor.isNotEmpty()) " · ${p.setor}" else "")

@Composable
private fun Letra(t: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 40.dp).widthIn(min = 40.dp).slot(on).clickable(onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(t, style = txt(if (t.length == 1) 16 else 12, if (on) Cor.creme else Cor.cinza, bold = true)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListaFora(lista: List<Pessoa>, vazio: Boolean, onEntrar: (Pessoa) -> Unit, onEditar: (Pessoa) -> Unit, onTeste: () -> Unit) {
    Titulo("QUEM ESTÁ LÁ FORA", "Toque em ENTRAR para abrir o portão")
    if (vazio) {
        Text("Ninguém cadastrado ainda.", style = txt(13, Cor.creme2))
        Text("Toque em CADASTRAR lá embaixo ou carregue os dados de teste.", style = txt(10, Cor.cinza), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        BotaoCinza("CARREGAR DADOS DE TESTE", Modifier.fillMaxWidth(), tamanho = 13, onClick = onTeste)
        return
    }
    if (lista.isEmpty()) { Text("Todo mundo já entrou hoje.", style = txt(13, Cor.creme2)); Text("Amanhã todos voltam para cá.", style = txt(10, Cor.cinza)); return }
    // em vez de digitar: as iniciais dos nomes que estão lá fora; tocando numa letra, só aparecem esses nomes
    fun inicial(p: Pessoa) = dobra(p.nome.trim()).firstOrNull()?.uppercaseChar() ?: '#'
    val letras = lista.map { inicial(it) }.distinct().sorted()
    var letra by remember { mutableStateOf<Char?>(null) }
    if (letra != null && letra !in letras) letra = null
    FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Letra("TODOS", letra == null, Modifier.testTag("letra_todos")) { letra = null }
        for (c in letras) Letra(c.toString(), letra == c, Modifier.testTag("letra_$c")) { letra = if (letra == c) null else c }
    }
    LazyColumn(contentPadding = PadLista) {
        itemsIndexed(lista.filter { letra == null || inicial(it) == letra }, key = { _, p -> p.id }) { i, p ->
            Linha(i, p, p.nome, subPessoa(p), p.carro?.let { "${if (it.moto) "Moto" else "Carro"}: ${it.modelo} ${it.placa}".trim() },
                botao = { Botao("ENTRAR", tamanho = 13) { onEntrar(p) } }, onSegurar = { onEditar(p) }, onToque = null)
        }
    }
}

@Composable
private fun ListaDentro(repo: Repo, lista: List<Visita>, onSair: (Visita) -> Unit, onEditar: (String) -> Unit) {
    Titulo("QUEM ESTÁ NO QTH", "Toque em SAIR quando a pessoa for embora")
    if (lista.isEmpty()) { Text("Ninguém no QTH agora.", style = txt(13, Cor.creme2)); return }
    LazyColumn(contentPadding = PadLista) {
        itemsIndexed(lista, key = { _, v -> v.id }) { i, v ->
            Linha(i, repo.pessoa(v.pid), v.nome, "Entrou às ${hora(v.entrada)}", extraVisita(repo, v),
                botao = { BotaoVermelho("SAIR", tamanho = 13) { onSair(v) } }, onSegurar = { onEditar(v.pid) }, onToque = null)
        }
    }
}

@Composable
private fun ListaSaida(repo: Repo, dentro: List<Visita>, saiu: List<Visita>, onSair: (Visita) -> Unit) {
    Titulo("SAÍDA", "Toque em SAIR e veja a pessoa saindo pelo portão")
    if (dentro.isEmpty() && saiu.isEmpty()) { Text("Ninguém no QTH agora.", style = txt(13, Cor.creme2)); return }
    LazyColumn(contentPadding = PadLista) {
        itemsIndexed(dentro, key = { _, v -> "d" + v.id }) { i, v ->
            Linha(i, repo.pessoa(v.pid), v.nome, "Entrou às ${hora(v.entrada)}", extraVisita(repo, v),
                botao = { BotaoVermelho("SAIR", tamanho = 13) { onSair(v) } }, onSegurar = null, onToque = null)
        }
        if (saiu.isNotEmpty()) item(key = "titulo_saiu") {
            Text("JÁ SAÍRAM HOJE", style = txt(12, Cor.creme2, bold = true), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        }
        itemsIndexed(saiu, key = { _, v -> "s" + v.id }) { i, v ->
            Linha(i, repo.pessoa(v.pid), v.nome, "${hora(v.entrada)} até ${hora(v.saida ?: 0)}", extraVisita(repo, v),
                botao = {}, onSegurar = null, onToque = null)
        }
    }
}

// ---------------- barra de slots (menu) ----------------

private val ICONES = mapOf(
    "casa" to listOf("......##......", ".....####.....", "....######....", "...########...", "..##########..", ".############.", "..##########..", "..###....###..", "..###....###..", "..###....###..", "..##########.."),
    "entra" to listOf(".#########....", ".#.......#....", ".#...#...#....", ".#....#..#....", "##########....", ".#....#..#....", ".#...#...#....", ".#.......#....", ".#########...."),
    "sai" to listOf("....#########.", "....#.......#.", ".#..#.......#.", "..#.#.......#.", "##########..#.", "..#.#.......#.", ".#..#.......#.", "....#.......#.", "....#########."),
    "mais" to listOf("....####......", "...######.....", "...######.....", "...######..##.", "....####..####", "...........##.", "..########....", ".##########...", ".##########...", ".##########..."),
    "doc" to listOf("..#######.....", "..#.....##....", "..#.....###...", "..#.###...#...", "..#.......#...", "..#.#####.#...", "..#.......#...", "..#.#####.#...", "..#.......#...", "..#########..."),
    "eng" to listOf(".....####.....", "..##.####.##..", "..##########..", "...###..###...", ".####....####.", ".####....####.", "...###..###...", "..##########..", "..##.####.##..", ".....####....."),
)

@Composable
private fun Icone(nome: String, cor: Color, modifier: Modifier) {
    val g = ICONES[nome] ?: return
    Canvas(modifier) {
        val k = minOf(size.width / 14f, size.height / g.size).toInt().toFloat().coerceAtLeast(1f)
        val ox = (size.width - 14 * k) / 2; val oy = (size.height - g.size * k) / 2
        for ((j, row) in g.withIndex()) for ((i, ch) in row.withIndex()) if (ch == '#') drawRect(cor, Offset(ox + i * k, oy + j * k), Size(k, k))
    }
}

@Composable
private fun Slots(aba: Aba, nDentro: Int, nSaiu: Int, onAba: (Aba) -> Unit, onCadastrar: () -> Unit, onAjustes: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        @Composable
        fun S(t: String, ic: String, sel: Boolean, n: Int?, onClick: () -> Unit) {
            Box(Modifier.weight(1f).height(66.dp).slot(sel).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icone(ic, if (sel) Cor.creme else Cor.cinza, Modifier.size(36.dp, 28.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(t, style = txt(9, if (sel) Cor.creme else Cor.cinza, bold = sel).copy(fontSize = 8.sp, letterSpacing = 0.sp), maxLines = 1, softWrap = false)
                }
                if (n != null && n > 0) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).background(Cor.laranja).padding(horizontal = 4.dp)) {
                    Text("$n", style = txt(9, Cor.preto, bold = true))
                }
            }
        }
        S("INÍCIO", "casa", aba == Aba.INICIO, null) { onAba(Aba.INICIO) }
        S("ENTRADA", "entra", aba == Aba.ENTRADA, nDentro) { onAba(Aba.ENTRADA) }
        S("SAÍDA", "sai", aba == Aba.SAIDA, nSaiu) { onAba(Aba.SAIDA) }
        S("CADASTRAR", "mais", false, null, onCadastrar)
        S("AJUSTES", "eng", false, null, onAjustes)
    }
}

@Composable
private fun AvisoBarra(a: Aviso?, n: Int, modifier: Modifier, onFim: () -> Unit) {
    LaunchedEffect(n) { if (a != null) { delay(4000); onFim() } }
    AnimatedVisibility(a != null, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        val x = a ?: return@AnimatedVisibility
        Row(
            Modifier.padding(start = 10.dp, end = 10.dp, bottom = 92.dp).fillMaxWidth().painelFerro(rebites = false, dentro = Cor.preto).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(x.texto, style = txt(14, Color.White, bold = true), modifier = Modifier.weight(1f))
            if (x.desfazer != null) Text("DESFAZER", style = txt(13, Cor.amarelo, bold = true),
                modifier = Modifier.clickable { x.desfazer?.invoke(); onFim() }.padding(6.dp))
        }
    }
}

class Opcao(val id: String, val nome: String, val sub: String, val pessoa: Pessoa?)

/** Lista com caixinhas para marcar quem veio (ou vai) de carona. */
@Composable
private fun EscolheCaronas(
    titulo: String, dica: String, opcoes: List<Opcao>, marcados: Set<String>, botao: String, vermelho: Boolean = false, max: Int = 99,
    onFechar: () -> Unit, onConfirmar: (Set<String>) -> Unit,
) {
    var sel by remember { mutableStateOf(marcados) }
    Dialogo(onFechar) {
        Text(titulo, style = txt(19, bold = true))
        Text(dica, style = txt(13, Cor.creme2), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        if (opcoes.isEmpty()) Text("Não tem mais ninguém para marcar.", style = txt(14, Cor.cinza), modifier = Modifier.padding(vertical = 12.dp))
        else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
            itemsIndexed(opcoes, key = { _, o -> o.id }) { i, o ->
                val on = o.id in sel
                Row(
                    Modifier.testTag("carona_${o.id}").fillMaxWidth().padding(vertical = 2.dp).background(if (on) Cor.selecao else if (i % 2 == 0) Cor.linha1 else Cor.linha2)
                        .clickable { sel = if (on) sel - o.id else if (max == 1) setOf(o.id) else if (sel.size < max) sel + o.id else sel }.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (o.pessoa != null) Rosto(o.pessoa.avatar, Modifier.size(44.dp)) else Box(Modifier.size(44.dp).slot())
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(o.nome, style = txt(15, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(o.sub, style = txt(12, Cor.cinza), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Caixinha(on)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val n = sel.size
        val t = botao + when (n) { 0 -> ""; 1 -> " + 1 CARONA"; else -> " + $n CARONAS" }
        if (vermelho) BotaoVermelho(t, Modifier.fillMaxWidth()) { onConfirmar(sel) } else Botao(t, Modifier.fillMaxWidth()) { onConfirmar(sel) }
        Spacer(Modifier.height(8.dp))
        BotaoCinza("CANCELAR", Modifier.fillMaxWidth(), onClick = onFechar)
    }
}

@Composable
private fun Caixinha(on: Boolean) {
    Canvas(Modifier.size(28.dp)) {
        val b = 2.dp.toPx()
        drawRect(if (on) Cor.azul else Cor.borda)
        drawRect(if (on) Cor.azul else Color.White, Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b))
        if (on) {
            val w = size.width
            drawLine(Color.White, Offset(w * .22f, w * .52f), Offset(w * .42f, w * .72f), strokeWidth = 3.dp.toPx())
            drawLine(Color.White, Offset(w * .42f, w * .72f), Offset(w * .78f, w * .30f), strokeWidth = 3.dp.toPx())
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
private fun Config(repo: Repo, onFechar: () -> Unit, onPdf: () -> Unit) {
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
    Dialogo(onFechar) { Column(Modifier.heightIn(max = 600.dp).verticalScroll(rememberScrollState())) {
        Text("AJUSTES", style = txt(18, bold = true))
        Spacer(Modifier.height(12.dp))
        Text("Nome do controlador de acesso", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(6.dp))
        Campo(repo.porteiro, { repo.porteiro = it.take(40) }, "Seu nome", Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        Botao("GERAR PDF", Modifier.fillMaxWidth().testTag("ajustes_pdf"), tamanho = 14) { repo.salvar(); onPdf() }
        Spacer(Modifier.height(14.dp))
        var mudo by remember { mutableStateOf(Som.mudo) }
        Text("SOM DO APLICATIVO", style = txt(12, bold = true))
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("🔊 LIGADO", !mudo, Modifier.weight(1f).testTag("som_ligado")) { mudo = false; Som.mudo = false; (Som.tocador as? SomAndroid)?.salvaMudo(); Som.toca("botao") }
            Chip("🔇 MUDO", mudo, Modifier.weight(1f).testTag("som_mudo")) { mudo = true; Som.mudo = true; (Som.tocador as? SomAndroid)?.salvaMudo() }
        }
        Spacer(Modifier.height(14.dp))
        AjusteTempo()
        Spacer(Modifier.height(8.dp))
        BotaoCinza("CARREGAR DADOS DE TESTE", Modifier.fillMaxWidth(), tamanho = 12) { repo.carregarTeste(); onFechar() }
        Spacer(Modifier.height(8.dp))
        BotaoVermelho("APAGAR DADOS DE TESTE", Modifier.fillMaxWidth(), tamanho = 12) { repo.apagarTeste(); onFechar() }
        Spacer(Modifier.height(8.dp))
        BotaoCinza("CRÉDITOS DA ARTE", Modifier.fillMaxWidth(), tamanho = 12) { creditos = true }
        Spacer(Modifier.height(8.dp))
        Botao("FECHAR", Modifier.fillMaxWidth()) { repo.salvar(); onFechar() }
        Spacer(Modifier.height(10.dp))
        Text("Versão nativa 0.3.14", style = txt(9, Cor.cinza))
    } }
}
