package br.app.portaria.nativo.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.dados.Relatorio
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.dados.inicioDoDia
import java.io.File
import java.util.Calendar

/**
 * Aba RELATÓRIO: escolhe o dia (ou o mês), mostra o resumo e as linhas,
 * gera o PDF igual ao do app antigo e envia no WhatsApp ou mostra na tela.
 */
@Composable
fun TelaRelatorio(repo: Repo, modifier: Modifier, onAviso: (String) -> Unit, onVer: (File) -> Unit) {
    val ctx = LocalContext.current
    var mes by remember { mutableStateOf(false) }
    var ref by remember { mutableLongStateOf(inicioDoDia(repo.agora())) }
    var pdf by remember { mutableStateOf<File?>(null) }

    val a = if (mes) Relatorio.inicioDoMes(ref) else inicioDoDia(ref)
    val b = if (mes) Relatorio.fimDoMes(ref) else Relatorio.fimDoDia(ref)
    val linhas = Relatorio.linhas(repo, a, b)
    val hoje = inicioDoDia(repo.agora())
    val podeAvancar = b <= hoje
    fun anda(d: Int) {
        ref = Calendar.getInstance().apply { timeInMillis = a; if (mes) add(Calendar.MONTH, d) else add(Calendar.DAY_OF_MONTH, d) }.timeInMillis
        pdf = null
    }
    val titulo = if (mes) Relatorio.MESES[Calendar.getInstance().apply { timeInMillis = a }.get(Calendar.MONTH)].replaceFirstChar { it.uppercase() } +
        " de " + Calendar.getInstance().apply { timeInMillis = a }.get(Calendar.YEAR)
    else when (a) { hoje -> "Hoje · "; hoje - 86_400_000L -> "Ontem · "; else -> "" } + Relatorio.fD(a)

    Column(modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).painelFerro().padding(12.dp)) {
        Text("RELATÓRIO", style = txt(17, bold = true))
        Text("Folha de entradas e saídas para o RH", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Por dia", !mes, Modifier.testTag("rel_dia")) { mes = false; pdf = null }
            Chip("Por mês", mes, Modifier.testTag("rel_mes")) { mes = true; pdf = null }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BotaoCinza("◀", Modifier.width(52.dp).testTag("rel_ant"), tamanho = 14) { anda(-1) }
            Text(titulo, style = txt(15, bold = true), modifier = Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (podeAvancar) BotaoCinza("▶", Modifier.width(52.dp).testTag("rel_prox"), tamanho = 14) { anda(1) }
            else Spacer(Modifier.width(52.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Numero("ENTRADAS", linhas.size, Modifier.weight(1f))
            Numero("SAÍDAS", linhas.count { it.saida.isNotEmpty() }, Modifier.weight(1f))
            Numero("SEM SAÍDA", linhas.count { it.saida.isEmpty() }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        val f = pdf
        if (f == null) {
            Botao("GERAR PDF", Modifier.fillMaxWidth().testTag("gerar_pdf"), tamanho = 15) {
                val arq = File(Relatorio.pasta(ctx), Relatorio.arquivo(a, mes))
                pdf = try { Relatorio.gera(ctx, repo, a, b, mes, arq, repo.agora()) } catch (e: Exception) { onAviso("Não foi possível gerar o PDF"); null }
                if (pdf != null) onAviso("PDF gerado")
            }
        } else {
            Text(f.name.removeSuffix(".pdf"), style = txt(11, Cor.creme2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Botao("ENVIAR NO WHATSAPP", Modifier.fillMaxWidth().testTag("pdf_whats"), tamanho = 14) {
                try { Relatorio.whatsapp(ctx, f) } catch (e: Exception) { onAviso("Não foi possível enviar") }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BotaoCinza("VER PDF", Modifier.weight(1f).testTag("pdf_ver"), tamanho = 12) { onVer(f) }
                BotaoCinza("COMPARTILHAR", Modifier.weight(1f).testTag("pdf_comp"), tamanho = 12) {
                    try { Relatorio.compartilha(ctx, f) } catch (e: Exception) { onAviso("Não foi possível compartilhar") }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (linhas.isEmpty()) Text("Nenhuma entrada ou saída registrada neste período.", style = txt(11, Cor.cinza), modifier = Modifier.padding(top = 8.dp))
            var dia = -1L
            for ((i, l) in linhas.withIndex()) {
                if (mes && l.dia != dia) {
                    dia = l.dia
                    Text(Relatorio.longDay(dia), style = txt(11, Cor.creme2, bold = true),
                        modifier = Modifier.fillMaxWidth().background(Color(0xFFE8E2D6)).padding(horizontal = 8.dp, vertical = 5.dp))
                }
                Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) Cor.linha1 else Cor.linha2).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.nome, style = txt(12, bold = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(l.tipo, l.veiculo).filter { it.isNotEmpty() }.joinToString(" · "), style = txt(9, Cor.cinza), maxLines = 1)
                    }
                    Text(l.entrada.substringBefore('\n').take(5) + "  →  " + (l.saida.substringBefore('\n').take(5).ifEmpty { "—" }), style = txt(11, Cor.creme2))
                }
            }
        }
    }
}

@Composable
private fun Numero(t: String, n: Int, modifier: Modifier) {
    Column(modifier.slot().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$n", style = txt(19, bold = true))
        Text(t, style = txt(9, Cor.cinza))
    }
}

/** Mostra o PDF dentro do app, página por página. */
@Composable
fun VerPdf(f: File, onFechar: () -> Unit) {
    BackHandler(onBack = onFechar)
    val paginas = remember(f) {
        try {
            ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    (0 until r.pageCount).map { i ->
                        r.openPage(i).use { p ->
                            val bm = Bitmap.createBitmap(p.width * 2, p.height * 2, Bitmap.Config.ARGB_8888)
                            bm.eraseColor(android.graphics.Color.WHITE)
                            p.render(bm, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bm.asImageBitmap()
                        }
                    }
                }
            }
        } catch (e: Exception) { emptyList() }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF3A3C44)).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().background(Cor.fundo).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(f.name.removeSuffix(".pdf"), style = txt(14, bold = true), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("✕", style = txt(22), modifier = Modifier.testTag("fechar_pdf").clickable(onClick = onFechar).padding(8.dp))
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (paginas.isEmpty()) Text("Não foi possível abrir o PDF.", style = txt(13, Color.White))
            for (p in paginas) Image(p, null, Modifier.fillMaxWidth().background(Color.White), contentScale = ContentScale.FillWidth)
        }
    }
}
