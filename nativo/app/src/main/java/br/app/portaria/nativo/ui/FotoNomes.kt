package br.app.portaria.nativo.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import br.app.portaria.nativo.dados.Nomes
import br.app.portaria.nativo.dados.Pessoa
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.pixel.Avatar
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

/** Um nome achado na foto: dá para corrigir o texto ou desmarcar antes de cadastrar. */
class NomeLido(nome: String, marcado: Boolean) {
    var nome by mutableStateOf(nome)
    var marcado by mutableStateOf(marcado)
}

/**
 * Cadastrar por foto: tira uma foto (ou escolhe uma da galeria) de uma lista de nomes,
 * o celular lê os nomes e cadastra todo mundo com um boneco aleatório (dá para editar cada um depois).
 */
@Composable
fun FotoNomes(repo: Repo, onFechar: (String?) -> Unit, iniciais: List<String>? = null) {
    val ctx = LocalContext.current
    val lidos = remember { mutableStateListOf<NomeLido>().apply { iniciais?.forEach { add(NomeLido(it, !repo.nomeExiste(it))) } } }
    var lendo by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var tipo by remember { mutableStateOf("funcionario") }
    BackHandler { onFechar(null) }

    fun le(uri: Uri) {
        lendo = true; msg = null
        try {
            val img = InputImage.fromFilePath(ctx, uri)
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).process(img)
                .addOnSuccessListener { r ->
                    val achados = Nomes.extrai(r.text)
                    var novos = 0
                    for (n in achados) {
                        if (lidos.any { it.nome.equals(n, true) }) continue
                        val existe = repo.nomeExiste(n)
                        lidos.add(NomeLido(n, !existe)); if (!existe) novos++
                    }
                    msg = if (achados.isEmpty()) "Não achei nenhum nome nessa foto. Tente de novo, mais de perto e com boa luz."
                    else "Achei ${achados.size} ${if (achados.size == 1) "nome" else "nomes"}. Confira antes de cadastrar."
                    lendo = false
                }
                .addOnFailureListener { msg = "Não consegui ler a foto. Se for a primeira vez, o leitor de texto do Google ainda está baixando: tente de novo daqui a pouco (com internet)."; lendo = false }
        } catch (e: Exception) { msg = "Não consegui abrir a foto."; lendo = false }
    }

    var fotoUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) fotoUri?.let { le(it) } }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) le(u) }
    fun tiraFoto() {
        val f = File(File(ctx.cacheDir, "fotos").apply { mkdirs() }, "lista_${System.currentTimeMillis()}.jpg")
        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".arquivos", f)
        fotoUri = u
        try { camera.launch(u) } catch (e: Exception) { msg = "Não achei a câmera do celular." }
    }

    Column(Modifier.fillMaxSize().background(Cor.fundo).systemBarsPadding().imePadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("CADASTRAR POR FOTO", style = txt(19, bold = true), modifier = Modifier.weight(1f))
            Text("✕", style = txt(22), modifier = Modifier.testTag("fechar_foto").clickableSemEfeito { onFechar(null) }.padding(8.dp))
        }
        Text("Tire uma foto de uma lista com os nomes. Cada pessoa ganha um boneco aleatório; depois dá para editar.", style = txt(10, Cor.cinza))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Botao("TIRAR FOTO", Modifier.weight(1f).testTag("tirar_foto"), tamanho = 13) { tiraFoto() }
            BotaoCinza("GALERIA", Modifier.weight(1f).testTag("galeria"), tamanho = 13) { galeria.launch("image/*") }
        }
        if (lendo) Text("Lendo os nomes…", style = txt(12, Cor.creme2), modifier = Modifier.padding(top = 10.dp))
        msg?.let { Text(it, style = txt(11, Cor.creme2), modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f).fillMaxWidth().painelFerro().padding(10.dp).verticalScroll(rememberScrollState())) {
            if (lidos.isEmpty()) Text("Os nomes lidos aparecem aqui.", style = txt(11, Cor.cinza))
            for ((i, l) in lidos.withIndex()) {
                val existe = repo.nomeExiste(l.nome)
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).slot(l.marcado).testTag("marca_$i").clickableSemEfeito { if (!existe) l.marcado = !l.marcado },
                        contentAlignment = Alignment.Center) { if (l.marcado) Text("✓", style = txt(16, bold = true)) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Campo(l.nome, { l.nome = it.take(40) }, "Nome", Modifier.fillMaxWidth())
                        if (existe) Text("Já está cadastrado", style = txt(9, Cor.erro))
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Funcionários", tipo == "funcionario") { tipo = "funcionario" }
            Chip("Visitantes", tipo == "visitante") { tipo = "visitante" }
        }
        Spacer(Modifier.height(8.dp))
        val escolhidos = lidos.filter { it.marcado && it.nome.trim().length >= 3 && !repo.nomeExiste(it.nome) }
        Botao(if (escolhidos.isEmpty()) "CADASTRAR" else "CADASTRAR ${escolhidos.size} ${if (escolhidos.size == 1) "PESSOA" else "PESSOAS"}",
            Modifier.fillMaxWidth().testTag("cadastrar_lidos"), tamanho = 15) {
            if (escolhidos.isEmpty()) { msg = "Marque pelo menos um nome."; return@Botao }
            var n = 0
            for (l in escolhidos) {
                val nome = Nomes.bonito(l.nome)
                if (repo.nomeExiste(nome)) continue
                repo.salvarPessoa(Pessoa(nome = nome, tipo = tipo, avatar = Avatar.aleatorio(Nomes.mulher(nome))))
                n++
            }
            onFechar(if (n == 1) "1 pessoa cadastrada" else "$n pessoas cadastradas")
        }
    }
}
