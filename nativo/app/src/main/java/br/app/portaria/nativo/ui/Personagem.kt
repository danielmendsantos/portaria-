package br.app.portaria.nativo.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Paletas

/**
 * Visual do controlador de acesso: roupa, cabelo, pele e acessórios. Fica salvo.
 * (Por enquanto só existe este personagem; depois entram outros, como militar.)
 */
@Composable
fun Personagem(repo: Repo, onFechar: (String?) -> Unit, animar: Boolean = true) {
    var av by remember { mutableStateOf(repo.controlador) }
    Paletas.carrega()
    Column(Modifier.fillMaxSize().background(Cor.fundo).systemBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("PERSONAGEM", style = txt(19, bold = true), modifier = Modifier.weight(1f))
            Text("✕", style = txt(22), modifier = Modifier.testTag("fechar_personagem").clickableSemEfeito { onFechar(null) }.padding(8.dp))
        }
        Text("Como o controlador de acesso aparece na guarita", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(10.dp))

        Row(Modifier.fillMaxWidth().painelFerro().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(130.dp, 160.dp).slot().padding(3.dp)) { BonecoGrande(av, Modifier.fillMaxSize(), animar) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CONTROLADOR", style = txt(14, bold = true))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Homem", !av.fem) { if (av.fem) av = av.copy(fem = false, cabelo = "parted", saia = false) }
                    Chip("Mulher", av.fem) { if (!av.fem) av = av.copy(fem = true, cabelo = "ponytail", barba = "") }
                }
                BotaoCinza("ALEATÓRIO", Modifier.fillMaxWidth(), tamanho = 12) {
                    av = Avatar.aleatorio(av.fem).copy(chapeu = av.chapeu, oculos = av.oculos, barba = av.barba)
                }
                BotaoCinza("PADRÃO", Modifier.fillMaxWidth(), tamanho = 12) { av = Avatar.CONTROLADOR }
            }
        }

        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().painelFerro().padding(14.dp)) { PecasBoneco(av, acessorios = true) { av = it } }

        Spacer(Modifier.height(14.dp))
        Botao("SALVAR", Modifier.fillMaxWidth(), tamanho = 17) {
            repo.controlador = av; repo.salvar(); onFechar("Visual do controlador salvo")
        }
        Spacer(Modifier.height(30.dp))
    }
}
