package br.app.portaria.nativo.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.app.portaria.nativo.R
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Boneco
import br.app.portaria.nativo.pixel.Img

/** Cores da NAS: azul-marinho, vermelho e verde do logo, sobre fundo claro. */
object Cor {
    val fundo = Color(0xFFEEF2F7)
    val preto = Color(0xFF16233A)
    val linha1 = Color(0xFFFFFFFF)
    val linha2 = Color(0xFFF5F7FA)
    val creme = Color(0xFF16233A)      // texto principal
    val creme2 = Color(0xFF475467)     // texto secundário
    val cinza = Color(0xFF6B7585)
    val azul = Color(0xFF104682)
    val azulEscuro = Color(0xFF0B3260)
    val borda = Color(0xFFCBD3DE)
    val selecao = Color(0xFFE3EDF9)
    val met1 = Color(0xFFDDE3EB)
    val met2 = Color(0xFFF1F4F8)
    val met3 = Color(0xFFF8FAFC)
    val met4 = Color(0xFFFFFFFF)
    val verde = Color(0xFF15934A); val verdeLuz = Color(0xFF2DB264); val verdeSombra = Color(0xFF0D6B34); val verdeTexto = Color(0xFFFFFFFF)
    val vermelho = Color(0xFFE3342A); val vermelhoLuz = Color(0xFFF05A4F); val vermelhoSombra = Color(0xFFA8231B)
    val amarelo = Color(0xFFF5B700)
    val laranja = Color(0xFFE3342A)
    val erro = Color(0xFFD0302A)
    val ouro = Color(0xFF104682)
}

val Fonte = FontFamily(Font(R.font.inter, FontWeight.Normal), Font(R.font.inter_negrito, FontWeight.Bold))

/** Tamanhos pensados para a fonte antiga; a Inter fica um pouco maior para ler bem. */
fun txt(size: Int = 14, cor: Color = Cor.creme, bold: Boolean = false): TextStyle {
    val s = when { size <= 9 -> 11; size <= 12 -> size + 2; else -> size + 1 }
    return TextStyle(fontFamily = Fonte, fontSize = s.sp, color = cor, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = 0.sp, lineHeight = (s * 1.3f).sp)
}

/** Cartão branco com borda fina e cantos arredondados. */
fun Modifier.painelFerro(rebites: Boolean = true, dentro: Color = Cor.linha1, px: Dp = 1.dp) = this.drawBehind {
    val b = px.toPx().coerceAtLeast(1f); val raio = CornerRadius(14.dp.toPx())
    drawRoundRect(if (dentro == Cor.preto) Cor.preto else Cor.borda, cornerRadius = raio)
    drawRoundRect(dentro, Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b), CornerRadius(raio.x - b))
}

/** Caixa clara (campo, chip, item do menu). Selecionada fica azul. */
fun Modifier.slot(sel: Boolean = false, px: Dp = 3.dp) = this.drawBehind {
    val b = (if (sel) 2.dp else 1.dp).toPx(); val raio = CornerRadius(10.dp.toPx())
    drawRoundRect(if (sel) Cor.azul else Cor.borda, cornerRadius = raio)
    drawRoundRect(if (sel) Cor.selecao else Cor.linha1, Offset(b, b), Size(size.width - 2 * b, size.height - 2 * b), CornerRadius(raio.x - b))
}

/** Botão de jogo com relevo: afunda quando aperta. */
@Composable
fun Botao(
    texto: String,
    modifier: Modifier = Modifier,
    cor: Color = Cor.verde, luz: Color = Cor.verdeLuz, sombra: Color = Cor.verdeSombra, corTexto: Color = Cor.verdeTexto,
    tamanho: Int = 15,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val apertado by src.collectIsPressedAsState()
    val c = if (enabled) cor else Cor.met2
    Box(
        modifier
            .heightIn(min = 46.dp)
            .drawBehind {
                val p = 3.dp.toPx(); val w = size.width; val h = size.height; val d = if (apertado) p else 0f
                val raio = CornerRadius(10.dp.toPx())
                drawRoundRect(if (enabled) sombra else Cor.met1, Offset(0f, p), Size(w, h - p), raio)
                drawRoundRect(c, Offset(0f, d), Size(w, h - p), raio)
                if (c == Cor.met2 || c == Cor.linha1) drawRoundRect(Cor.borda, Offset(0f, d), Size(w, h - p), raio, style = Stroke(1.dp.toPx()))
            }
            .clickable(src, null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, style = txt(tamanho, if (enabled) corTexto else Cor.cinza, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (apertado) 3.dp else 0.dp, bottom = if (apertado) 0.dp else 3.dp))
    }
}

@Composable
fun BotaoVermelho(texto: String, modifier: Modifier = Modifier, tamanho: Int = 15, onClick: () -> Unit) =
    Botao(texto, modifier, Cor.vermelho, Cor.vermelhoLuz, Cor.vermelhoSombra, Color(0xFFFFFFFF), tamanho, onClick = onClick)

@Composable
fun BotaoCinza(texto: String, modifier: Modifier = Modifier, tamanho: Int = 15, onClick: () -> Unit) =
    Botao(texto, modifier, Cor.linha1, Cor.met4, Cor.met1, Cor.azul, tamanho, onClick = onClick)

@Composable
fun Chip(texto: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.slot(on).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = txt(12, if (on) Cor.creme else Cor.cinza, bold = on)) }
}

@Composable
fun Campo(
    valor: String,
    onValor: (String) -> Unit,
    dica: String,
    modifier: Modifier = Modifier,
    maiusculas: Boolean = false,
    palavras: Boolean = true,
) {
    BasicTextField(
        value = valor,
        onValueChange = onValor,
        singleLine = true,
        textStyle = txt(15, Cor.creme),
        cursorBrush = SolidColor(Cor.creme),
        keyboardOptions = KeyboardOptions(
            capitalization = when { maiusculas -> KeyboardCapitalization.Characters; palavras -> KeyboardCapitalization.Words; else -> KeyboardCapitalization.None },
        ),
        modifier = modifier,
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().slot().padding(horizontal = 12.dp, vertical = 13.dp)) {
                if (valor.isEmpty()) Text(dica, style = txt(15, Cor.cinza))
                inner()
            }
        },
    )
}

/** Desenha uma imagem de pixel ampliada sem borrar, centralizada. */
@Composable
fun PixelImg(img: ImageBitmap, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val k = minOf(size.width / img.width, size.height / img.height)
        val w = (img.width * k).toInt(); val h = (img.height * k).toInt()
        drawImage(img, dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
            dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
    }
}

fun Img.bitmap(): ImageBitmap = toBitmap().asImageBitmap()

/** Rosto do boneco dentro de um slot. */
@Composable
fun Rosto(avatar: Avatar, modifier: Modifier = Modifier.size(58.dp)) {
    val b = remember(avatar) { Boneco.cabeca(avatar).bitmap() }
    Box(modifier.slot(), contentAlignment = Alignment.Center) { PixelImg(b, Modifier.padding(4.dp).size(50.dp)) }
}

@Composable
fun Modifier.clickableSemEfeito(onClick: () -> Unit): Modifier =
    this.clickable(remember { MutableInteractionSource() }, null, onClick = onClick)

val PadLista = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 12.dp)
