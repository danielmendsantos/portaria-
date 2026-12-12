package br.app.portaria.nativo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.pixel.CameraCheia
import br.app.portaria.nativo.pixel.Guarita
import br.app.portaria.nativo.pixel.SalaAmpliada
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CabecaEscura = Color(0xFF2B2D35)
private val TextoClaro = Color(0xFFD9D2C2)

/** A sala do controlador ampliada: toque numa câmera da TV para ver de perto, ou no controlador para trocar o visual. */
@Composable
fun TelaSala(
    sala: SalaAmpliada, g: Guarita, quadro: () -> Long, minutoFixo: Int?, modifier: Modifier,
    onCamera: (Int) -> Unit, onPersonagem: () -> Unit, onVoltar: () -> Unit,
) {
    Column(modifier.fillMaxWidth().background(CabecaEscura)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("GUARITA", style = txt(15, Color.White, bold = true))
                Text("Toque numa câmera da TV ou no controlador", style = txt(10, TextoClaro))
            }
            BotaoCinza("VOLTAR", tamanho = 12, onClick = onVoltar)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            CenaView(
                sala, quadro, minutoFixo,
                modifier = Modifier.fillMaxHeight().aspectRatio(sala.w / sala.h.toFloat(), matchHeightConstraintsFirst = true).testTag("sala"),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val k = maxWidth / sala.w          // dp por pixel da cena
                    // cada quadrinho da TV abre aquela câmera
                    val tv = g.tv()
                    val cw = (tv[2] - 2) / 3; val ch = (tv[3] - 1) / 2
                    for (i in 0 until 6) {
                        val x0 = tv[0] + (i % 3) * (cw + 1); val y0 = tv[1] + (i / 3) * (ch + 1)
                        Box(Modifier.offset(k * x0, k * y0).size(k * cw, k * ch).testTag("camera_$i").clickableSemEfeito { onCamera(i) })
                    }
                    // o controlador (acompanha onde ele está a cada quadro)
                    quadro()
                    Box(
                        Modifier.offset(k * (g.guardaX - 14), k * (g.guardaY - 52)).size(k * 28, k * 58)
                            .testTag("controlador").clickableSemEfeito(onPersonagem),
                    )
                }
            }
        }
    }
}

private val dataHora = SimpleDateFormat("dd/MM/yyyy  HH:mm:ss", Locale("pt", "BR"))

/** Uma câmera em tela cheia, com chiado; dá para passar para a próxima ou escolher direto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelaCamera(
    c: CameraCheia, i: Int, quadro: () -> Long, minutoFixo: Int?, modifier: Modifier,
    onTroca: (Int) -> Unit, onVoltar: () -> Unit,
) {
    var agora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(500); agora = System.currentTimeMillis() } }
    Column(modifier.fillMaxWidth().background(Color(0xFF151815))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("CÂMERAS", style = txt(15, Color.White, bold = true))
                Text("Câmera ${i + 1} de ${c.total}", style = txt(10, TextoClaro))
            }
            BotaoCinza("VOLTAR", tamanho = 12, onClick = onVoltar)
        }
        CenaView(c, quadro, minutoFixo) {
            val hora = if (minutoFixo != null) "%02d:%02d:00".format(minutoFixo / 60, minutoFixo % 60) else dataHora.format(Date(agora))
            if ((agora / 600) % 2 == 0L || minutoFixo != null)
                Text("● REC", style = txt(12, Color(0xFFFF4A3A), bold = true), modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
            Text("CAM %02d · %s".format(i + 1, c.nome(i)), style = txt(12, Color.White, bold = true),
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
            Text(hora, style = txt(12, Color.White), modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BotaoCinza("◀ ANTERIOR", Modifier.weight(1f), tamanho = 12) { onTroca(-1) }
                BotaoCinza("PRÓXIMA ▶", Modifier.weight(1f), tamanho = 12) { onTroca(1) }
            }
            Spacer(Modifier.height(10.dp))
            for ((titulo, faixa) in listOf("PORTARIA" to (0 until c.total).filter { !c.doPredio(it) }, "PRÉDIO" to (0 until c.total).filter { c.doPredio(it) })) {
                if (faixa.isEmpty()) continue
                Text(titulo, style = txt(10, TextoClaro, bold = true), modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in faixa) Chip("${k + 1} · ${c.nome(k)}", k == i, Modifier.testTag("cam_chip_$k")) { onTroca(k - i) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
