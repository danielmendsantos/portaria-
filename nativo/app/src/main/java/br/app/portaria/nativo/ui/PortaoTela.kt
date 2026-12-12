package br.app.portaria.nativo.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import br.app.portaria.nativo.R
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.pixel.Mini
import br.app.portaria.nativo.pixel.Palco
import br.app.portaria.nativo.pixel.Tela
import br.app.portaria.nativo.pixel.minutoAgora
import kotlin.math.floor

/** Cores do portão (tiradas da arte do controlador de acesso). */
object Oliva {
    val fundo = Color(0xFF2B261E)
    val painel = Color(0xFF3A3328)
    val borda = Color(0xFF0E0A06)
    val luz = Color(0xFF5A5040)
    val texto = Color(0xFFECE0C4)
    val texto2 = Color(0xFFB8AC90)
    val laranja = Color(0xFFC98A2C)
    val laranjaLuz = Color(0xFFE2B26A)
    val laranjaSombra = Color(0xFF8A5C1C)
    val apagado = Color(0xFF6E6450)
    val verde = Color(0xFF4E8A44)
    val verdeLuz = Color(0xFF7CB86A)
    val verdeSombra = Color(0xFF2E5A28)
}

val Pixelify = FontFamily(Font(R.font.pixelify, FontWeight.Normal))
fun ptxt(size: Int = 14, cor: Color = Oliva.texto) = TextStyle(fontFamily = Pixelify, fontSize = size.sp, color = cor)

private fun DrawScope.q(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x, y), Size(w, h))

/** Caixa com borda preta grossa e relevo, como os botões da arte. */
fun Modifier.caixaPixel(base: Color, luz: Color, sombra: Color, px: Float = 3f) = this.drawBehind {
    val p = px.dp.toPx(); val w = size.width; val h = size.height
    q(0f, 0f, w, h, Oliva.borda)
    q(p, p, w - 2 * p, h - 2 * p, base)
    q(p, p, w - 2 * p, p, luz)
    q(p, h - 2 * p, w - 2 * p, p, sombra)
}

@Composable
fun BotaoPixel(texto: String, modifier: Modifier = Modifier, cor: String = "laranja", tamanho: Int = 17, onClick: () -> Unit) {
    val (b, l, s, tc) = when (cor) {
        "verde" -> listOf(Oliva.verde, Oliva.verdeLuz, Oliva.verdeSombra, Oliva.texto)
        "cinza" -> listOf(Oliva.apagado, Color(0xFF8E846C), Color(0xFF4A4334), Oliva.texto)
        else -> listOf(Oliva.laranja, Oliva.laranjaLuz, Oliva.laranjaSombra, Oliva.borda)
    }
    Box(modifier.heightIn(min = 50.dp).caixaPixel(b, l, s).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(texto, style = ptxt(tamanho, tc), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Ícones de carro e moto (pixel a pixel). */
private val ICONE_CARRO = listOf("...kkkkkk....", "..kwwkwwwk...", ".kccccccccck.", "kcccccccccccK", "kcckkcccckkck", ".kkddkkkkddk.", "...kk....kk..")
private val ICONE_MOTO = listOf("........kk...", ".......kc....", "..kkkkkkk....", ".kccccccck...", "kkk.kkk.kkk..", "kdk.....kdk..", ".k.......k...")

/** A cena do portão com os nomes em cima de cada um. Toque na pessoa para marcar a entrada. */
@Composable
fun PortaoView(
    portao: Palco, quadro: () -> Long, minutoFixo: Int?, modifier: Modifier = Modifier,
    onToque: (String) -> Unit, onSegurar: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val dens = LocalDensity.current
    val fonte = remember {
        try { ResourcesCompat.getFont(ctx, R.font.pixelify) } catch (e: Exception) { null } ?: Typeface.DEFAULT_BOLD
    }
    BoxWithConstraints(modifier.fillMaxWidth().background(Oliva.fundo)) {
        val larg = with(dens) { maxWidth.toPx() }
        val alt = with(dens) { maxHeight.toPx() }
        val esc = larg / portao.w
        val hCena = floor(alt / esc).toInt()
        portao.ajusta(hCena)
        val tela = remember(portao.h) { Tela(portao.w, portao.h) }
        val bmp = remember(portao.h) { Bitmap.createBitmap(portao.w, portao.h, Bitmap.Config.ARGB_8888) }
        val pinta = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = fonte } }
        Canvas(
            Modifier.fillMaxSize().pointerInput(portao) {
                detectTapGestures(
                    onTap = { o -> portao.quem(o.x / esc, o.y / esc)?.let(onToque) },
                    onLongPress = { o -> portao.quem(o.x / esc, o.y / esc)?.let(onSegurar) },
                )
            },
        ) {
            quadro()
            portao.desenha(tela, minutoFixo ?: minutoAgora())
            bmp.setPixels(tela.px, 0, tela.w, 0, 0, tela.w, tela.h)
            drawImage(bmp.asImageBitmap(), dstSize = IntSize((portao.w * esc).toInt(), (portao.h * esc).toInt()), filterQuality = FilterQuality.None)
            rotulos(portao, esc, pinta)
        }
    }
}

private fun DrawScope.rotulos(portao: Palco, esc: Float, pinta: Paint) {
    val tam = esc * 2.7f
    pinta.textSize = tam
    val alt = tam * 1.3f
    val borda = esc * .35f
    val feitos = mutableListOf<FloatArray>()
    val canvas = drawContext.canvas.nativeCanvas
    val lista = portao.rotulos().sortedByDescending { it.topo }
    for (r in lista) {
        val nome = r.nome.substringBefore(' ').ifEmpty { r.nome }
        val tw = pinta.measureText(nome)
        val w = tw + esc * 2f
        val cx = r.cx * esc
        var x0 = cx - w / 2
        x0 = x0.coerceIn(esc * .5f, size.width - w - esc * .5f)
        var y0 = r.topo * esc - alt - esc * 1.2f
        // não deixa um nome cobrir o outro: sobe até achar lugar
        var tent = 0
        while (tent++ < 40 && feitos.any { f -> !(x0 + w < f[0] || f[0] + f[2] < x0 || y0 + alt < f[1] || f[1] + f[3] < y0) }) y0 -= esc * .8f
        feitos += floatArrayOf(x0, y0, w, alt)
        q(x0, y0, w, alt, Oliva.borda)
        q(x0 + borda, y0 + borda, w - 2 * borda, alt - 2 * borda, Color(0xFF1E1A14))
        q(x0 + borda, y0 + borda, w - 2 * borda, borda, Color(0xFF463E32))
        // setinha apontando para a cabeça
        val ponta = r.topo * esc - esc * .3f
        if (ponta > y0 + alt) q(cx - borda / 2, y0 + alt, borda, ponta - (y0 + alt), Color(0xFF1E1A14))
        pinta.color = android.graphics.Color.rgb(236, 224, 196)
        canvas.drawText(nome, x0 + esc, y0 + alt * .78f, pinta)
        val ic = when (r.veiculo) { "carro" -> ICONE_CARRO; "moto" -> ICONE_MOTO; else -> null }
        if (ic != null) {
            val k = esc * .42f
            val iw = 13 * k + esc * 1.2f; val ih = 7 * k + esc * 1.2f
            val ix = cx - iw / 2; val iy = y0 - ih - esc * .2f
            q(ix, iy, iw, ih, Oliva.borda)
            q(ix + borda, iy + borda, iw - 2 * borda, ih - 2 * borda, Oliva.laranja)
            for ((j, linha) in ic.withIndex()) for ((i, ch) in linha.withIndex()) {
                val c = when (ch) { 'k', 'K' -> Oliva.borda; 'c' -> Oliva.texto; 'w' -> Color(0xFF789696); 'd' -> Color(0xFF928E86); else -> null } ?: continue
                q(ix + esc * .6f + i * k, iy + esc * .6f + j * k, k + .5f, k + .5f, c)
            }
            feitos += floatArrayOf(ix, iy, iw, ih)
        }
    }
}

/** Menu de baixo: Funcionários, Entrada, Saída. */
@Composable
fun MenuPortao(aba: Aba, nDentro: Int, onAba: (Aba) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFF1B1813)).drawBehind {
            q(0f, 0f, size.width, 2.dp.toPx(), Color(0xFF4A4234))
        }.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        @Composable
        fun B(t: String, a: Aba, n: Int = 0) {
            val on = aba == a
            Column(
                Modifier.weight(1f).height(54.dp).drawBehind {
                    val r = 3.dp.toPx()
                    if (on) {
                        q(0f, 0f, size.width, size.height, Color(0xFFE8DCC0))
                        q(0f, size.height - r, size.width, r, Color(0xFFB9A57A))
                    } else {
                        q(0f, 0f, size.width, size.height, Color(0xFF2C2720))
                        q(0f, size.height - r, size.width, r, Color(0xFF221E18))
                    }
                }.clickable { onAba(a) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text(t + if (n > 0) " ($n)" else "", maxLines = 1,
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF1E1A14) else Color(0xFFB8AC90)))
                Box(Modifier.padding(top = 5.dp).width(22.dp).height(3.dp).background(if (on) Color(0xFF6E8A3E) else Color.Transparent))
            }
        }
        B("Funcionários", Aba.INICIO)
        B("Entrada", Aba.ENTRADA, nDentro)
        B("Saída", Aba.SAIDA)
    }
}

/** Janela no estilo do portão. */
@Composable
fun JanelaPortao(onFechar: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onFechar)
    Box(Modifier.fillMaxSize().background(Color(0xB30E0A06)).clickable(onClick = onFechar), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(18.dp).fillMaxWidth().caixaPixel(Oliva.painel, Oliva.luz, Color(0xFF241F18), 4f)
                .clickable(remember { MutableInteractionSource() }, null) {}.padding(18.dp),
        ) { content() }
    }
}

@Composable
fun MiniRosto(p: Pessoa, tam: Int = 48) {
    val b = remember(p.avatar) { Mini.img(p.avatar, 0, false).let { im -> im.toBitmap().asImageBitmap() } }
    Box(Modifier.size(tam.dp).caixaPixel(Color(0xFF655E4E), Color(0xFF7A715E), Color(0xFF4A4436), 2f), contentAlignment = Alignment.Center) {
        PixelImg(b, Modifier.padding(4.dp).fillMaxSize())
    }
}

/**
 * Toque numa pessoa: pergunta se marca a entrada.
 * Quem tem carro ou moto pode entrar com o veículo e dar carona.
 */
@Composable
fun DialogoEntrada(p: Pessoa, outros: List<Pessoa>, onFechar: () -> Unit, onAPe: () -> Unit, onVeiculo: (List<Pessoa>) -> Unit, saida: Boolean = false) {
    val verbo = if (saida) "Sair" else "Entrar"
    var carona by remember { mutableStateOf(false) }
    val marcados = remember { mutableStateListOf<String>() }
    val moto = p.carro?.moto == true
    val nomeV = if (moto) "moto" else "carro"
    val max = if (moto) 1 else 4
    JanelaPortao(onFechar) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniRosto(p, 56)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.nome, style = ptxt(20), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = (if (p.tipo == "visitante") "Visitante" else if (p.avatar.fem) "Funcionária" else "Funcionário") +
                    (if (p.setor.isNotEmpty()) " · ${p.setor}" else "")
                Text(sub, style = ptxt(13, Oliva.texto2))
                p.carro?.let { Text("${if (it.moto) "Moto" else "Carro"}: ${it.modelo} ${it.placa}".trim(), style = ptxt(13, Oliva.laranjaLuz)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (!carona) {
            Text(if (saida) "Marcar a saída?" else "Marcar a entrada?", style = ptxt(17))
            Spacer(Modifier.height(12.dp))
            BotaoPixel(if (p.carro != null) "$verbo a pé" else verbo, Modifier.fillMaxWidth(), "verde", onClick = onAPe)
            if (p.carro != null) {
                Spacer(Modifier.height(8.dp))
                BotaoPixel("$verbo de $nomeV", Modifier.fillMaxWidth()) { if (outros.isEmpty()) onVeiculo(emptyList()) else carona = true }
            }
            Spacer(Modifier.height(8.dp))
            BotaoPixel("Cancelar", Modifier.fillMaxWidth(), "cinza", onClick = onFechar)
        } else {
            Text("Dar carona para alguém?", style = ptxt(17))
            Text(if (moto) "Na moto cabe mais 1 pessoa." else "No carro cabem mais 4 pessoas.", style = ptxt(13, Oliva.texto2))
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(outros, key = { it.id }) { o ->
                    val on = o.id in marcados
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .caixaPixel(if (on) Color(0xFF5A4A2A) else Color(0xFF2F2A21), if (on) Oliva.laranja else Oliva.luz, Color(0xFF1E1A14), 2f)
                            .clickable {
                                if (on) marcados.remove(o.id)
                                else { if (marcados.size >= max) marcados.removeAt(0); marcados.add(o.id) }
                            }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MiniRosto(o, 38)
                        Spacer(Modifier.width(10.dp))
                        Text(o.nome, style = ptxt(16), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.size(24.dp).caixaPixel(if (on) Oliva.laranja else Color(0xFF1E1A14), Oliva.borda, Oliva.borda, 2f), contentAlignment = Alignment.Center) {
                            if (on) Text("✓", style = ptxt(15, Oliva.borda))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            BotaoPixel(if (marcados.isEmpty()) "$verbo sem carona" else "$verbo (${marcados.size + 1} pessoas)", Modifier.fillMaxWidth(), "verde") {
                onVeiculo(outros.filter { it.id in marcados })
            }
            Spacer(Modifier.height(8.dp))
            BotaoPixel("Voltar", Modifier.fillMaxWidth(), "cinza") { carona = false; marcados.clear() }
        }
    }
}
