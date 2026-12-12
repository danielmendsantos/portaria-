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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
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

/** Cores claras, de empresa arrumada (madeira, creme, verde e laranja da marca). */
object Cor {
    val fundo = Color(0xFFF4EFE6)
    val preto = Color(0xFF2B2D35)
    val linha1 = Color(0xFFFFFDF8)
    val linha2 = Color(0xFFF6F1E7)
    val creme = Color(0xFF2B2D35)      // texto principal
    val creme2 = Color(0xFF5A5E6A)     // texto secundário
    val cinza = Color(0xFF8A8E98)
    val fer0 = Color(0xFF6B4A30)
    val fer1 = Color(0xFF9A7048)
    val fer3 = Color(0xFFC99A6A)
    val fer4 = Color(0xFFE6C496)
    val met1 = Color(0xFFE8E2D6)
    val met2 = Color(0xFFF1ECE2)
    val met3 = Color(0xFFFAF7F1)
    val met4 = Color(0xFFFFFFFF)
    val verde = Color(0xFF3E9A5A); val verdeLuz = Color(0xFF6CC07A); val verdeSombra = Color(0xFF2A6A3E); val verdeTexto = Color(0xFFFFFFFF)
    val vermelho = Color(0xFFD0503A); val vermelhoLuz = Color(0xFFF07A60); val vermelhoSombra = Color(0xFF8E3424)
    val amarelo = Color(0xFFF0A030)
    val laranja = Color(0xFFF08A30)
    val erro = Color(0xFFD04030)
    val ouro = Color(0xFFB0702A)
    // caixinha de marcar (caronas)
    val azul = Color(0xFF3E9A5A)
    val borda = Color(0xFF9A7048)
    val selecao = Color(0xFFE6F2E2)
}

val Fonte = FontFamily(Font(R.font.inter, FontWeight.Normal), Font(R.font.inter_negrito, FontWeight.Bold))

/** Tamanhos pensados para a fonte pixel antiga; a Inter fica um pouco maior para ler bem. */
fun txt(size: Int = 14, cor: Color = Cor.creme, bold: Boolean = false): TextStyle {
    val s = when { size <= 9 -> 11; size <= 12 -> size + 2; else -> size + 1 }
    return TextStyle(fontFamily = Fonte, fontSize = s.sp, color = cor, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = 0.sp, lineHeight = (s * 1.3f).sp)
}

private fun DrawScope.r(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x, y), Size(w, h))

/** Painel com moldura de madeira e parafusos nos cantos. */
fun Modifier.painelFerro(rebites: Boolean = true, dentro: Color = Cor.fundo, px: Dp = 3.dp) = this.drawBehind {
    val p = px.toPx(); val w = size.width; val h = size.height
    r(0f, 0f, w, h, Cor.fer0)
    r(p, p, w - 2 * p, h - 2 * p, Cor.fer3)
    r(p, p, w - 2 * p, p, Cor.fer4)
    r(p, h - 2 * p, w - 2 * p, p, Cor.fer1)
    r(2 * p, 2 * p, w - 4 * p, h - 4 * p, Cor.preto)
    r(3 * p, 3 * p, w - 6 * p, h - 6 * p, dentro)
    if (rebites) for ((a, b) in listOf(3 * p to 3 * p, w - 5 * p to 3 * p, 3 * p to h - 5 * p, w - 5 * p to h - 5 * p)) {
        r(a, b, 2 * p, 2 * p, Cor.fer4); r(a + p, b + p, p, p, Cor.fer0)
    }
}

/** Slot (como os do inventário de um jogo). */
fun Modifier.slot(sel: Boolean = false, px: Dp = 3.dp) = this.drawBehind {
    val p = px.toPx(); val w = size.width; val h = size.height
    if (sel) r(-p, -p, w + 2 * p, h + 2 * p, Cor.creme)
    r(0f, 0f, w, h, Cor.preto)
    r(p, p, w - 2 * p, h - 2 * p, if (sel) Cor.met2 else Cor.met1)
    r(p, p, w - 2 * p, p, if (sel) Cor.met4 else Cor.met3)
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
                r(0f, 0f, w, h, Cor.preto)
                r(p, p + d, w - 2 * p, h - 2 * p - d, c)
                if (!apertado) r(p, p, w - 2 * p, p, if (enabled) luz else Cor.met3)
                r(p, h - 2 * p, w - 2 * p, p, if (enabled) sombra else Cor.met1)
            }
            .clickable(src, null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, style = txt(tamanho, if (enabled) corTexto else Cor.cinza, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (apertado) 3.dp else 0.dp))
    }
}

@Composable
fun BotaoVermelho(texto: String, modifier: Modifier = Modifier, tamanho: Int = 15, onClick: () -> Unit) =
    Botao(texto, modifier, Cor.vermelho, Cor.vermelhoLuz, Cor.vermelhoSombra, Color(0xFFFFFFFF), tamanho, onClick = onClick)

@Composable
fun BotaoCinza(texto: String, modifier: Modifier = Modifier, tamanho: Int = 15, onClick: () -> Unit) =
    Botao(texto, modifier, Cor.met2, Cor.met4, Cor.met1, Cor.creme, tamanho, onClick = onClick)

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
