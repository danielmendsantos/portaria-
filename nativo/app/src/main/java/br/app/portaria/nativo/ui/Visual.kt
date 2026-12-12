package br.app.portaria.nativo.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.material3.Text
import br.app.portaria.nativo.R
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Boneco
import br.app.portaria.nativo.pixel.PixelCanvas

object Cor {
    val fundo = Color(0xFF141B33)
    val painel = Color(0xFF1F2B4D)
    val painel2 = Color(0xFF2A3A66)
    val contorno = Color(0xFF0B0F1E)
    val amarelo = Color(0xFFF2B632)
    val verde = Color(0xFF2FB36B)
    val vermelho = Color(0xFFE2513B)
    val azul = Color(0xFF3B5BFD)
    val texto = Color(0xFFFFF7E6)
    val texto2 = Color(0xFFB8C1DD)
    val creme = Color(0xFFFFF1D6)
}

val Pixelify = FontFamily(Font(R.font.pixelify, FontWeight.Normal), Font(R.font.pixelify_bold, FontWeight.Bold))

fun txt(size: Int = 16, cor: Color = Cor.texto, bold: Boolean = false) =
    TextStyle(fontFamily = Pixelify, fontSize = size.sp, color = cor, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

val Recorte = CutCornerShape(5.dp)

/** Caixa com borda grossa e cantos cortados, jeito de jogo. */
fun Modifier.pixelBox(fundo: Color = Cor.painel, borda: Color = Cor.contorno, largura: Dp = 3.dp) =
    this.border(largura, borda, Recorte).background(fundo, Recorte)

/** Botão de jogo: afunda quando aperta. */
@Composable
fun BotaoPixel(
    texto: String,
    modifier: Modifier = Modifier,
    cor: Color = Cor.amarelo,
    corTexto: Color = Cor.contorno,
    tamanho: Int = 16,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val apertado by src.collectIsPressedAsState()
    val base = if (enabled) cor else Color(0xFF59607A)
    Box(
        modifier
            .background(Cor.contorno, Recorte)
            .padding(top = if (apertado) 4.dp else 0.dp, bottom = if (apertado) 0.dp else 4.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .border(3.dp, Cor.contorno, Recorte)
                .background(base, Recorte)
                .clickable(src, null, enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(texto, style = txt(tamanho, if (enabled) corTexto else Cor.texto2, bold = true), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp))
        }
    }
}

@Composable
fun Chip(texto: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .border(3.dp, Cor.contorno, Recorte)
            .background(if (on) Cor.amarelo else Cor.painel2, Recorte)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = txt(15, if (on) Cor.contorno else Cor.texto, bold = on)) }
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
        textStyle = txt(18, Cor.contorno),
        cursorBrush = SolidColor(Cor.contorno),
        keyboardOptions = KeyboardOptions(
            capitalization = when { maiusculas -> KeyboardCapitalization.Characters; palavras -> KeyboardCapitalization.Words; else -> KeyboardCapitalization.None },
        ),
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().border(3.dp, Cor.contorno, Recorte).background(Cor.creme, Recorte)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (valor.isEmpty()) Text(dica, style = txt(18, Color(0xFF9A8F7A)))
                inner()
            }
        },
    )
}

/** Mostra um bonequinho ampliado sem borrar. passo anima as pernas. */
@Composable
fun Bonequinho(avatar: Avatar, modifier: Modifier = Modifier, so_cabeca: Boolean = false, andando: Boolean = false) {
    var t by remember { mutableLongStateOf(0L) }
    if (andando) LaunchedEffect(avatar) {
        val t0 = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - t0) / 1_000_000 }
    }
    val alt = if (so_cabeca) 11 else 20
    val bmp = remember(avatar, so_cabeca) { Bitmap.createBitmap(14, alt, Bitmap.Config.ARGB_8888) }
    val pc = remember(avatar, so_cabeca) { PixelCanvas(14, alt) }
    Canvas(modifier) {
        val passo = if (!andando) 0 else if ((t / 160) % 2 == 0L) 1 else 2
        pc.clear(0)
        Boneco.desenha(pc, avatar, 1, if (so_cabeca) 1 else 1, passo, sombra = false)
        bmp.setPixels(pc.px, 0, pc.w, 0, 0, pc.w, pc.h)
        val k = minOf(size.width / pc.w, size.height / pc.h).toInt().coerceAtLeast(1)
        val w = pc.w * k; val h = pc.h * k
        drawImage(bmp.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()),
            dstSize = IntSize(w, h), filterQuality = FilterQuality.None)
    }
}

@Composable
fun Selo(texto: String, cor: Color, modifier: Modifier = Modifier) {
    Box(modifier.border(2.dp, Cor.contorno, Recorte).background(cor, Recorte).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(texto, style = txt(12, Cor.contorno, bold = true))
    }
}

@Composable
fun Linha(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

val PadLista = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 110.dp)

@Composable
fun Cor_(c: Color, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).border(if (on) 4.dp else 3.dp, if (on) Cor.amarelo else Cor.contorno, Recorte).background(c, Recorte).clickable(onClick = onClick))
}

@Composable
fun Modifier.clickableSemEfeito(onClick: () -> Unit): Modifier =
    this.clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
