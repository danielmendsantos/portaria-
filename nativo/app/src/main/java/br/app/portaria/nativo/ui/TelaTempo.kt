package br.app.portaria.nativo.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.dados.Alerta
import br.app.portaria.nativo.dados.AlertaCelular
import br.app.portaria.nativo.dados.Tempo
import java.text.SimpleDateFormat
import java.util.Locale

private fun icone(c: String) = when (c) {
    "Tempestade com raios" -> "⛈"
    "Chuva forte", "Chovendo" -> "🌧"
    "Garoa" -> "🌦"
    "Nublado" -> "☁"
    "Frio" -> "🥶"
    "Sol" -> "☀"
    "Céu limpo" -> "🌙"
    else -> "·"
}

/** Faixa fina embaixo do topo: o tempo agora na cidade e, se houver, o alerta oficial (toque para ler). */
@Composable
fun FaixaTempo(onAlertas: () -> Unit) {
    val c = Tempo.condicao
    val al = Tempo.alertas
    if (c.isEmpty() && al.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        if (c.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            val temp = Tempo.temperatura?.let { " · %.0f°C".format(it) } ?: ""
            Text("${icone(c)} $c$temp", style = txt(11, Cor.creme), modifier = Modifier.weight(1f), maxLines = 1)
            if (Tempo.cidade.isNotEmpty()) Text(Tempo.cidade, style = txt(10, Cor.cinza), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (al.isNotEmpty()) {
            val a = al.first()
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp).background(Color(a.cor)).padding(2.dp)
                    .background(Cor.preto).testTag("faixa_alerta").clickableSemEfeito(onAlertas)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).background(Color(a.cor)))
                Spacer(Modifier.width(6.dp))
                Text("⚠ ${a.fonte}: ${a.titulo}", style = txt(11, Cor.creme, bold = true), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (al.size > 1) " +${al.size - 1} · LER" else " LER", style = txt(10, Cor.amarelo, bold = true))
            }
        }
    }
}

private val fHora = SimpleDateFormat("dd/MM 'às' HH:mm", Locale("pt", "BR"))
private fun data(s: String) = try {
    fHora.format(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(s)!!)
} catch (e: Exception) { s }

/** Os alertas oficiais, com o texto exatamente como a fonte mandou. */
@Composable
fun Alertas(lista: List<Alerta> = Tempo.alertas, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    Dialogo(onFechar) {
        Text("ALERTAS OFICIAIS", style = txt(17, bold = true))
        Text("Texto exatamente como foi enviado pela fonte oficial", style = txt(9, Cor.cinza))
        Spacer(Modifier.height(8.dp))
        Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) {
            if (lista.isEmpty()) Text("Nenhum alerta oficial valendo agora para ${Tempo.cidade.ifEmpty { "este lugar" }}.", style = txt(12, Cor.creme2))
            lista.forEach { a ->
                Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).background(Color(a.cor)).padding(start = 4.dp).background(Cor.met1).padding(10.dp)) {
                    Text(a.fonte.uppercase(), style = txt(10, Cor.amarelo, bold = true))
                    Text(a.titulo, style = txt(14, bold = true))
                    if (a.severidade.isNotEmpty()) Text("Severidade: ${a.severidade}", style = txt(11, Cor.creme2))
                    if (a.inicio.isNotBlank()) Text("De ${data(a.inicio)} até ${data(a.fim)}", style = txt(11, Cor.creme2))
                    if (a.recebido > 0) Text("Recebido em ${fHora.format(a.recebido)}", style = txt(11, Cor.creme2))
                    Spacer(Modifier.height(6.dp))
                    Text(a.texto, style = txt(11, Cor.creme))
                    if (a.link.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Abrir o aviso no site do INMET ›", style = txt(11, Cor.amarelo, bold = true),
                            modifier = Modifier.clickableSemEfeito {
                                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(a.link))) } catch (e: Exception) {}
                            })
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Botao("FECHAR", Modifier.fillMaxWidth(), onClick = onFechar)
    }
}

/** Em Ajustes: como está o tempo aqui (pela localização atual), atualizar agora e ler os alertas que chegam no celular. */
@Composable
fun AjusteTempo() {
    val ctx = LocalContext.current
    var mudou by remember { mutableIntStateOf(0) }
    val pedeLocal = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { mudou++; Tempo.pedido = true }
    // volta das configurações do Android: confere de novo se o acesso foi liberado
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1000); mudou++ } }
    mudou.let { }
    Text("TEMPO E ALERTAS", style = txt(12, bold = true))
    val estado = when {
        Tempo.erro.isNotEmpty() -> Tempo.erro
        Tempo.condicao.isNotEmpty() -> "${Tempo.condicao}${Tempo.temperatura?.let { " · %.0f°C".format(it) } ?: ""}" +
            (if (Tempo.cidade.isNotEmpty()) " em ${Tempo.cidade}" else "") + " (localização atual do celular)"
        else -> "Buscando o tempo pela localização atual..."
    }
    Text(estado, style = txt(10, Cor.cinza))
    Spacer(Modifier.height(6.dp))
    if (!Tempo.temLocal(ctx)) {
        BotaoCinza("PERMITIR LOCALIZAÇÃO", Modifier.fillMaxWidth(), tamanho = 12) {
            pedeLocal.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
        }
        Spacer(Modifier.height(6.dp))
    }
    if (!AlertaCelular.disponivel(ctx)) {
        Text("Alertas que chegam no celular: só na versão \"com alertas\" do app (o Play Protect pode bloquear a instalação dela).", style = txt(9, Cor.cinza))
    } else if (AlertaCelular.temAcesso(ctx)) {
        Text("✓ Lendo os alertas de emergência que chegam neste celular", style = txt(10, Cor.creme2))
    } else {
        BotaoCinza("LER ALERTAS DA DEFESA CIVIL QUE CHEGAM NO CELULAR", Modifier.fillMaxWidth().testTag("ajuste_alerta_celular"), tamanho = 11) {
            val i = if (android.os.Build.VERSION.SDK_INT >= 30)
                Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, AlertaCelular.componente(ctx).flattenToString())
            else Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            try { ctx.startActivity(i) } catch (e: Exception) {
                try { ctx.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) } catch (e2: Exception) {}
            }
        }
        Text("Ative \"Portaria Nativo\" no acesso a notificações. Se o Android disser \"configuração restrita\": " +
            "Configurações > Apps > Portaria Nativo > ⋮ > Permitir configurações restritas, e tente de novo.", style = txt(9, Cor.cinza))
    }
    Spacer(Modifier.height(6.dp))
    BotaoCinza("ATUALIZAR O TEMPO AGORA", Modifier.fillMaxWidth(), tamanho = 12) { Tempo.pedido = true }
}
