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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.dados.Visita
import br.app.portaria.nativo.pixel.Cena
import br.app.portaria.nativo.pixel.Cenas
import br.app.portaria.nativo.pixel.Hora
import br.app.portaria.nativo.pixel.Palco
import br.app.portaria.nativo.pixel.PixelCanvas
import kotlinx.coroutines.delay
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class Aba(val titulo: String, val cena: String, val rotulo: String) {
    INICIO("Início", "inicio", "Lá fora"),
    ENTRADA("Entrada", "dentro", "No QTH"),
    SAIDA("Saída", "saida", "Foram embora"),
}

private val hm = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
fun hora(t: Long): String = hm.format(Date(t))
fun dobra(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

class Aviso(val texto: String, val desfazer: (() -> Unit)?)

/** Estado da tela principal: as três cenas continuam vivas quando troca de aba. */
class Palcos {
    val fora = Palco(Cenas["inicio"])
    val dentro = Palco(Cenas["dentro"])
    val saida = Palco(Cenas["saida"])
    fun de(a: Aba) = when (a) { Aba.INICIO -> fora; Aba.ENTRADA -> dentro; Aba.SAIDA -> saida }
}

@Composable
fun App(repo: Repo, horaFixa: Hora? = null, animar: Boolean = true) {
    val palcos = remember { Palcos() }
    var aba by remember { mutableStateOf(Aba.INICIO) }
    var editar by remember { mutableStateOf<String?>(null) } // id da pessoa ou "" para nova
    var config by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<Aviso?>(null) }
    var avisoN by remember { mutableIntStateOf(0) }
    var perguntaCarro by remember { mutableStateOf<Pessoa?>(null) }
    var horaAgora by remember { mutableStateOf(Hora.de(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); horaAgora = Hora.de(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) } }
    val h = horaFixa ?: horaAgora

    val dentroIds = repo.dentro().map { it.pid }.toSet()
    val fora = repo.pessoas.filter { it.id !in dentroIds }.sortedBy { dobra(it.nome) }
    val dentro = repo.dentro().sortedByDescending { it.entrada }
    val saiu = repo.saidasHoje()

    // a cena acompanha a lista
    palcos.fora.sync(fora.map { it.id to it.avatar })
    palcos.dentro.sync(dentro.mapNotNull { v -> repo.pessoa(v.pid)?.let { v.pid to it.avatar } }, chegando = true)
    palcos.saida.sync(saiu.mapNotNull { v -> repo.pessoa(v.pid)?.let { v.pid to it.avatar } })

    fun avisa(t: String, d: (() -> Unit)?) { aviso = Aviso(t, d); avisoN++ }

    fun entrar(p: Pessoa, deCarro: Boolean) {
        val v = repo.entrar(p, deCarro) ?: return
        palcos.fora.entra(p.id, p.avatar)
        avisa("${p.nome.substringBefore(' ')} entrou" + if (deCarro) " de carro" else "") { repo.desfazer(v, true) }
    }

    fun sair(v: Visita) {
        val p = repo.pessoa(v.pid)
        val s = repo.sair(v.pid) ?: return
        if (p != null) palcos.dentro.sai(p.id, p.avatar)
        avisa("${v.nome.substringBefore(' ')} saiu") { repo.desfazer(s, false) }
    }

    if (editar != null) {
        BackHandler { editar = null }
        Cadastro(repo, editar!!.ifEmpty { null }, onFechar = { msg -> editar = null; if (msg != null) avisa(msg, null) })
        return
    }

    Box(Modifier.fillMaxSize().background(Cor.fundo)) {
        Column(Modifier.fillMaxSize()) {
            Topo(repo, onConfig = { config = true })
            Box(Modifier.padding(horizontal = 10.dp).border(3.dp, Cor.contorno)) {
                CenaView(Cenas[aba.cena], palcos.de(aba), h, animar)
                val n = when (aba) { Aba.INICIO -> fora.size; Aba.ENTRADA -> dentro.size; Aba.SAIDA -> saiu.size }
                Selo("${aba.rotulo.uppercase()} · $n", Cor.amarelo, Modifier.padding(6.dp).align(Alignment.TopEnd))
            }
            Abas(aba, fora.size, dentro.size, saiu.size) { aba = it }
            var busca by remember(aba) { mutableStateOf("") }
            Campo(busca, { busca = it }, "Buscar nome", Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp))
            val q = dobra(busca.trim())
            when (aba) {
                Aba.INICIO -> ListaFora(fora.filter { q.isEmpty() || dobra(it.nome + " " + it.setor).contains(q) },
                    vazio = repo.pessoas.isEmpty(),
                    onEntrar = { p -> if (p.carro != null) perguntaCarro = p else entrar(p, false) },
                    onEditar = { editar = it.id }, onTeste = { repo.carregarTeste() })
                Aba.ENTRADA -> ListaDentro(repo, dentro.filter { q.isEmpty() || dobra(it.nome).contains(q) }, onSair = { sair(it) }, onEditar = { editar = it })
                Aba.SAIDA -> ListaSaida(repo, saiu.filter { q.isEmpty() || dobra(it.nome).contains(q) })
            }
        }
        if (aba == Aba.INICIO) BotaoPixel("+ CADASTRAR", Modifier.align(Alignment.BottomEnd).padding(16.dp).width(190.dp), cor = Cor.verde, corTexto = Cor.texto) { editar = "" }
        AvisoBarra(aviso, avisoN, Modifier.align(Alignment.BottomStart)) { aviso = null }
    }

    perguntaCarro?.let { p ->
        Dialogo(onFechar = { perguntaCarro = null }) {
            Text("Como ${p.nome.substringBefore(' ')} chegou?", style = txt(20, bold = true))
            Spacer(Modifier.height(14.dp))
            BotaoPixel("A PÉ", Modifier.fillMaxWidth(), cor = Cor.painel2, corTexto = Cor.texto) { perguntaCarro = null; entrar(p, false) }
            Spacer(Modifier.height(10.dp))
            BotaoPixel("DE CARRO · ${p.carro?.placa ?: ""}", Modifier.fillMaxWidth()) { perguntaCarro = null; entrar(p, true) }
        }
    }
    if (config) Config(repo, onFechar = { config = false })
}

@Composable
fun CenaView(cena: Cena, palco: Palco, h: Hora, animar: Boolean = true) {
    var t by remember { mutableLongStateOf(0L) }
    if (animar) LaunchedEffect(palco) {
        var ultimo = 0L
        while (true) withFrameNanos { n ->
            if (ultimo != 0L) palco.passo(((n - ultimo) / 1e9f).coerceAtMost(0.1f))
            ultimo = n; t = n / 1_000_000
        }
    }
    val pc = remember { PixelCanvas(Cenas.W, Cenas.H) }
    val bmp = remember { Bitmap.createBitmap(Cenas.W, Cenas.H, Bitmap.Config.ARGB_8888) }
    Canvas(Modifier.fillMaxWidth().aspectRatio(Cenas.W / Cenas.H.toFloat())) {
        pc.clear(0xFF000000.toInt())
        Cenas.desenha(pc, cena, h, if (animar) t else 1500L, palco.gente)
        bmp.setPixels(pc.px, 0, pc.w, 0, 0, pc.w, pc.h)
        drawImage(bmp.asImageBitmap(), dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
    }
}

@Composable
private fun Topo(repo: Repo, onConfig: () -> Unit) {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); agora = System.currentTimeMillis() } }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("NAS PORTARIA", style = txt(22, Cor.amarelo, bold = true))
            Text("Controlador: ${repo.porteiro}", style = txt(13, Cor.texto2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(hora(agora), style = txt(26, bold = true), modifier = Modifier.padding(end = 10.dp))
        Box(Modifier.size(44.dp).pixelBox(Cor.painel2).clickable(onClick = onConfig), contentAlignment = Alignment.Center) {
            Text("⚙", style = txt(22))
        }
    }
}

@Composable
private fun Abas(aba: Aba, nFora: Int, nDentro: Int, nSaiu: Int, onAba: (Aba) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (a in Aba.entries) {
            val on = a == aba
            val n = when (a) { Aba.INICIO -> nFora; Aba.ENTRADA -> nDentro; Aba.SAIDA -> nSaiu }
            Box(
                Modifier.weight(1f).pixelBox(if (on) Cor.amarelo else Cor.painel).clickable { onAba(a) }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(a.titulo, style = txt(16, if (on) Cor.contorno else Cor.texto, bold = true))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.background(if (on) Cor.contorno else Cor.painel2, Recorte).padding(horizontal = 6.dp, vertical = 1.dp)) {
                        Text("$n", style = txt(13, if (on) Cor.amarelo else Cor.texto2, bold = true))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cartao(p: Pessoa?, nome: String, sub: String, acao: String, corAcao: Color, onAcao: () -> Unit, onSegurar: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).pixelBox(Cor.painel)
            .combinedClickable(onClick = onAcao, onLongClick = onSegurar).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).background(Cor.painel2, Recorte), contentAlignment = Alignment.Center) {
            if (p != null) Bonequinho(p.avatar, Modifier.size(44.dp), so_cabeca = true)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(nome, style = txt(18, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, style = txt(13, Cor.texto2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (acao.isNotEmpty()) Selo(acao, corAcao)
    }
}

private fun subPessoa(p: Pessoa) = listOfNotNull(
    if (p.tipo == "visitante") "Visitante" else p.setor.ifEmpty { "Funcionário" },
    p.carro?.let { "${it.modelo} ${it.placa}".trim() },
).joinToString(" · ")

@Composable
private fun ListaFora(lista: List<Pessoa>, vazio: Boolean, onEntrar: (Pessoa) -> Unit, onEditar: (Pessoa) -> Unit, onTeste: () -> Unit) {
    if (vazio) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Ninguém cadastrado ainda", style = txt(18, bold = true))
            Text("Toque em + CADASTRAR ou carregue os dados de teste.", style = txt(14, Cor.texto2), modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
            BotaoPixel("CARREGAR DADOS DE TESTE", Modifier.fillMaxWidth(), cor = Cor.painel2, corTexto = Cor.texto, onClick = onTeste)
        }
        return
    }
    LazyColumn(contentPadding = PadLista) {
        item { Text("Toque no nome para a pessoa ENTRAR", style = txt(13, Cor.texto2), modifier = Modifier.padding(bottom = 4.dp)) }
        items(lista, key = { it.id }) { p -> Cartao(p, p.nome, subPessoa(p), "ENTRAR ▶", Cor.verde, { onEntrar(p) }, { onEditar(p) }) }
    }
}

@Composable
private fun ListaDentro(repo: Repo, lista: List<Visita>, onSair: (Visita) -> Unit, onEditar: (String) -> Unit) {
    if (lista.isEmpty()) { Vazio("Ninguém no QTH agora", "Quem entrar aparece aqui."); return }
    LazyColumn(contentPadding = PadLista) {
        item { Text("Toque no nome quando a pessoa SAIR", style = txt(13, Cor.texto2), modifier = Modifier.padding(bottom = 4.dp)) }
        items(lista, key = { it.id }) { v ->
            val p = repo.pessoa(v.pid)
            Cartao(p, v.nome, "Entrou ${hora(v.entrada)}" + if (v.deCarro) " · de carro ${v.placa}" else "", "◀ SAIR", Cor.vermelho, { onSair(v) }, { onEditar(v.pid) })
        }
    }
}

@Composable
private fun ListaSaida(repo: Repo, lista: List<Visita>) {
    if (lista.isEmpty()) { Vazio("Ninguém saiu hoje", "Quem sair aparece aqui, com a hora."); return }
    LazyColumn(contentPadding = PadLista) {
        items(lista, key = { it.id }) { v ->
            Cartao(repo.pessoa(v.pid), v.nome, "${hora(v.entrada)} – ${hora(v.saida ?: 0)}" + if (v.deCarro) " · de carro" else "", "", Cor.painel2, {})
        }
    }
}

@Composable
private fun Vazio(t: String, s: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(t, style = txt(18, bold = true))
        Text(s, style = txt(14, Cor.texto2), modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun AvisoBarra(a: Aviso?, n: Int, modifier: Modifier, onFim: () -> Unit) {
    LaunchedEffect(n) { if (a != null) { delay(4000); onFim() } }
    AnimatedVisibility(a != null, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        val x = a ?: return@AnimatedVisibility
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 84.dp).fillMaxWidth().pixelBox(Cor.contorno, Cor.amarelo).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(x.texto, style = txt(17, bold = true), modifier = Modifier.weight(1f))
            if (x.desfazer != null) Text("DESFAZER", style = txt(15, Cor.amarelo, bold = true),
                modifier = Modifier.clickable { x.desfazer?.invoke(); onFim() }.padding(6.dp))
        }
    }
}

@Composable
fun Dialogo(onFechar: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onFechar)
    Box(Modifier.fillMaxSize().background(Color(0xAA05070F)).clickable(onClick = onFechar), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).fillMaxWidth().pixelBox(Cor.painel, Cor.contorno, 4.dp).clickable(remember { MutableInteractionSource() }, null) {}.padding(18.dp)) { content() }
    }
}

@Composable
private fun Config(repo: Repo, onFechar: () -> Unit) {
    Dialogo(onFechar) {
        Text("Configurações", style = txt(22, Cor.amarelo, bold = true))
        Spacer(Modifier.height(12.dp))
        Text("Nome do controlador de acesso (teste)", style = txt(14, Cor.texto2))
        Spacer(Modifier.height(6.dp))
        Campo(repo.porteiro, { repo.porteiro = it.take(40) }, "Seu nome", Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        BotaoPixel("CARREGAR DADOS DE TESTE", Modifier.fillMaxWidth(), cor = Cor.painel2, corTexto = Cor.texto) { repo.carregarTeste(); onFechar() }
        Spacer(Modifier.height(10.dp))
        BotaoPixel("APAGAR DADOS DE TESTE", Modifier.fillMaxWidth(), cor = Cor.vermelho, corTexto = Cor.texto) { repo.apagarTeste(); onFechar() }
        Spacer(Modifier.height(10.dp))
        BotaoPixel("FECHAR", Modifier.fillMaxWidth()) { repo.salvar(); onFechar() }
        Spacer(Modifier.height(10.dp))
        Text("Versão nativa 0.1 · em construção", style = txt(12, Cor.texto2))
    }
}
