package br.app.portaria.nativo

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import br.app.portaria.nativo.dados.Repo
import android.graphics.Bitmap
import br.app.portaria.nativo.pixel.Arte
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Cena
import br.app.portaria.nativo.pixel.Dentro
import br.app.portaria.nativo.pixel.Escritorio
import br.app.portaria.nativo.pixel.Esperando
import br.app.portaria.nativo.pixel.Guarita
import br.app.portaria.nativo.pixel.Paletas
import br.app.portaria.nativo.pixel.Portao
import br.app.portaria.nativo.pixel.Fila
import br.app.portaria.nativo.pixel.Saida
import br.app.portaria.nativo.pixel.Tela
import java.io.File
import br.app.portaria.nativo.ui.App
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tira prints das telas (vão junto com o APK) e confere o básico de entrada e saída. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TelasTest {
    @get:Rule val rule = createComposeRule()

    private lateinit var repo: Repo

    @Before fun prepara() {
        Arte.init(ApplicationProvider.getApplicationContext())
        repo = Repo(null)
        repo.porteiro = "Daniel"
        repo.carregarTeste()
        val ps = repo.pessoas.toList()
        for (p in ps.take(5)) repo.entrar(p)
        repo.sair(ps[0].id); repo.sair(ps[1].id)
    }

    private fun foto(nome: String) {
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/telas/$nome.png")
    }

    @Test fun arte() {
        assertNotNull(Arte.img("cena/sala.png"))
        assertNotNull(Arte.img("cena/fora.png"))
        assertNotNull(Arte.img("lpc/body/bodies/male/walk.png"))
        Paletas.carrega()
        assertEquals(7, Paletas.pele.size)
    }

    @Test fun dados() {
        assertEquals(20, repo.pessoas.size)
        assertEquals(3, repo.dentro().size)
        assertEquals(2, repo.saidasHoje().size)
        val p = repo.pessoas.last()
        assertTrue(repo.entrar(p) != null)
        assertTrue(repo.entrar(p) == null) // não entra duas vezes
        assertTrue(repo.sair(p.id) != null)
        repo.apagarTeste()
        assertEquals(0, repo.pessoas.size)
    }

    @Test fun telasDia() {
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 15 * 60 + 40, animar = false) }
        foto("1_inicio")
        rule.onNodeWithText("Entrada (3)").performClick(); foto("2_entrada")
        rule.onNodeWithText("Saída").performClick(); foto("3_saida")
        rule.onNodeWithText("Saíram hoje: 2 ›").performClick(); foto("3b_saiu_hoje")
        rule.onNodeWithText("Fechar").performClick(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Funcionários").performClick(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("+").performClick(); foto("4_cadastro")
        rule.onNodeWithText("MONTAR").performClick(); foto("5_cadastro_montar")
    }

    /** Salva a cena ampliada 3x (para conferir a animação em vários momentos). */
    private fun salva(c: Cena, nome: String, minuto: Int = 15 * 60) {
        val t = Tela(c.w, c.h); c.desenha(t, minuto)
        val b = Bitmap.createBitmap(c.w * 3, c.h * 3, Bitmap.Config.ARGB_8888)
        val linha = IntArray(c.w * 3)
        for (y in 0 until c.h * 3) { for (x in 0 until c.w * 3) linha[x] = t.px[(y / 3) * c.w + x / 3]; b.setPixels(linha, 0, c.w * 3, 0, y, c.w * 3, 1) }
        File("build/telas").mkdirs()
        File("build/telas/$nome.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun roda(c: Cena, s: Float) { var t = 0f; while (t < s) { c.passo(0.05f); t += 0.05f } }

    @Test fun cenaGuarita() {
        val g = Guarita()
        val ps = repo.pessoas.toList()
        val fora = ps.map { Esperando(it.id, it.avatar, if (it.carro != null) "prata" else null) }
        g.sync(fora, listOf("x1" to "azul", "x2" to "vermelho"))
        roda(g, 1f); salva(g, "c1_guarita_parado")
        val pe = ps.first { it.carro == null }
        g.entra(pe.id, pe.avatar, null)
        g.sync(fora.filter { it.id != pe.id }, listOf("x1" to "azul", "x2" to "vermelho"))
        roda(g, 1.6f); salva(g, "c2_guarda_levantou")
        roda(g, 1.6f); salva(g, "c3_guarda_aperta")
        roda(g, 2.5f); salva(g, "c4_portao_abre")
        roda(g, 3f); salva(g, "c5_entrando")
        roda(g, 15f); salva(g, "c6_guarda_voltou")
        assertTrue(g.rua.atores.none { it.id == pe.id })
        // de carro
        val car = fora.first { it.carro != null }
        g.entra(car.id, car.av, "prata")
        roda(g, 9f); salva(g, "c7_carro_entrando")
        roda(g, 20f)
        assertTrue(g.rua.atores.none { it.id == car.id })
        assertTrue(g.rua.vagas.any { it?.first == car.id })
        salva(g, "c8_noite", 22 * 60)
    }

    @Test fun cenaEscritorio() {
        val e = Escritorio()
        val ps = repo.pessoas.toList()
        e.sync(ps.take(9).map { Dentro(it.id, it.avatar, it.tipo == "visitante") })
        roda(e, 2f); salva(e, "c9_escritorio")
        roda(e, 40f); salva(e, "c10_escritorio_depois")
        e.sync(ps.take(10).map { Dentro(it.id, it.avatar, false) })
        roda(e, 2.5f); salva(e, "c11_escritorio_chegou")
        e.sync(ps.drop(1).take(9).map { Dentro(it.id, it.avatar, false) })
        roda(e, 200f)
        salva(e, "c12_escritorio_noite", 21 * 60)
    }

    @Test fun cenaSaida() {
        val s = Saida()
        val ps = repo.pessoas.toList()
        s.sync(listOf(ps[0].id to "preto", ps[1].id to "branco", "x3" to "verde"))
        roda(s, .5f)
        s.sai(ps[2].id, ps[2].avatar, null)
        roda(s, 3f); salva(s, "c13_saida_ape")
        roda(s, 3f); salva(s, "c14_saida_portao")
        s.sai(ps[0].id, Avatar(), "preto")
        roda(s, 7f); salva(s, "c15_saida_carro")
        roda(s, 30f)
        assertTrue(s.rua.atores.isEmpty())
    }

    @Test fun cenaPortao() {
        val g = Portao(); g.ajusta(200)
        val ps = repo.pessoas.toList()
        fun fila(l: List<br.app.portaria.nativo.dados.Pessoa>) = l.map { Fila(it.id, it.nome, it.avatar, it.carro?.let { c -> if (c.moto) "moto" else "carro" }, "azul") }
        g.sync(fila(ps)); roda(g, 6f); salva(g, "p1_portao")
        assertEquals(20, g.rotulos().size)
        val pe = ps.first { it.carro == null }
        g.entraAPe(pe.id); g.sync(fila(ps.filter { it.id != pe.id }))
        roda(g, 2.5f); salva(g, "p2_vai_ao_painel")
        roda(g, 1.6f); salva(g, "p3_cancela_abrindo")
        roda(g, 2.2f); salva(g, "p4_passando")
        roda(g, 15f); salva(g, "p5_fechou")
        assertTrue(g.gente[pe.id] == null)
        assertTrue(!g.ocupado)
        assertTrue(g.cancela < .05f)
        // de carro com 2 caronas
        val mot = ps.first { it.carro != null && !it.carro!!.moto }
        val car = ps.filter { it.carro == null && it.id != pe.id }.take(2)
        val sobra = ps.filter { it.id != pe.id && it.id != mot.id && it !in car }
        g.entraDeVeiculo(mot.id, "carro", "azul", car.map { it.id }); g.sync(fila(sobra))
        roda(g, 3f); salva(g, "p6_saindo_da_tela")
        roda(g, 4f); salva(g, "p7_carro_chega")
        roda(g, 2.5f); salva(g, "p8_carro_entra")
        roda(g, 25f); salva(g, "p9_voltaram")
        assertTrue(!g.ocupado)
        assertEquals(sobra.size, g.gente.size)
        // moto
        val mo = ps.first { it.carro?.moto == true }
        g.entraDeVeiculo(mo.id, "moto", "vermelho", emptyList()); g.sync(fila(sobra.filter { it.id != mo.id }))
        roda(g, 8.5f); salva(g, "p10_moto")
        roda(g, 25f)
        assertTrue(!g.ocupado)
    }

    @Test fun portaoVarios() {
        val g = Portao(); g.ajusta(200)
        val ps = repo.pessoas.toList()
        g.sync(ps.map { Fila(it.id, it.nome, it.avatar, null, "azul") }); roda(g, 1f)
        val (a, b, c) = ps.filter { it.carro == null }.take(3)
        g.entraAPe(a.id); roda(g, .6f)
        g.entraAPe(b.id); roda(g, 3f)
        g.entraAPe(c.id); roda(g, 1.5f); salva(g, "p11_varios_passando")
        assertTrue(g.cancela > .9f)            // continua aberta enquanto chegam pessoas
        roda(g, 25f); salva(g, "p12_varios_fechou")
        assertTrue(g.gente[a.id] == null && g.gente[b.id] == null && g.gente[c.id] == null)
        assertTrue(!g.ocupado)
        assertTrue(g.cancela < .05f)
    }

    @Test fun dialogoCarona() {
        rule.mainClock.autoAdvance = false
        val mot = repo.pessoas.first { it.carro != null && !it.carro!!.moto && !repo.estaDentro(it.id) }
        rule.setContent { br.app.portaria.nativo.ui.DialogoEntrada(mot, repo.pessoas.filter { !repo.estaDentro(it.id) && it.id != mot.id }, {}, {}, {}) }
        foto("8_entrada_dialogo")
        rule.onNodeWithText("Entrar de carro").performClick(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText(repo.pessoas.filter { !repo.estaDentro(it.id) && it.id != mot.id }[0].nome).performClick()
        foto("9_carona")
    }

    @Test fun cenaGalpao() {
        val g = br.app.portaria.nativo.pixel.Galpao(); g.ajusta(200)
        val ps = repo.pessoas.toList()
        fun d(l: List<br.app.portaria.nativo.dados.Pessoa>) = l.map { br.app.portaria.nativo.pixel.DentroG(it.id, it.nome, it.avatar, null) }
        g.sync(d(ps.take(10))); roda(g, 1f); salva(g, "g1_galpao")
        roda(g, 20f); salva(g, "g2_galpao_depois")
        g.sync(d(ps.take(11))); roda(g, 1.2f); salva(g, "g3_chegando")
        g.sync(d(ps.take(9))); roda(g, 1.5f); salva(g, "g4_indo_embora")
        roda(g, 20f)
        assertEquals(9, g.rotulos().size)
    }

    @Test fun cenaPortaoSaida() {
        val g = Portao(saida = true); g.ajusta(200)
        val ps = repo.pessoas.toList().take(8)
        fun fila(l: List<br.app.portaria.nativo.dados.Pessoa>) = l.map { Fila(it.id, it.nome, it.avatar, it.carro?.let { c -> if (c.moto) "moto" else "carro" }, "azul") }
        g.sync(fila(ps)); roda(g, 2f); salva(g, "s1_saida")
        val pe = ps.first { it.carro == null }
        g.entraAPe(pe.id); g.sync(fila(ps.filter { it.id != pe.id }))
        roda(g, 5f); salva(g, "s2_abrindo")
        roda(g, 2.5f); salva(g, "s3_saindo")
        roda(g, 20f); salva(g, "s4_fechou")
        assertTrue(g.gente[pe.id] == null && !g.ocupado && g.cancela < .05f)
        val mot = ps.first { it.carro != null }
        val sobra = ps.filter { it.id != pe.id && it.id != mot.id }
        g.entraDeVeiculo(mot.id, "carro", "vermelho", emptyList()); g.sync(fila(sobra))
        roda(g, 7f); salva(g, "s5_carro")
        roda(g, 2.5f); salva(g, "s6_carro_saindo")
        roda(g, 30f)
        assertTrue(!g.ocupado)
    }

    @Test fun aviso() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF2B261E))) {
                br.app.portaria.nativo.ui.AvisoBarra(br.app.portaria.nativo.ui.Aviso("Ana entrou de carro com Bruno", {}, 1), 1,
                    androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {}
            }
        }
        foto("10_aviso")
    }

    @Test fun noite() {
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 22 * 60, animar = false) }
        foto("6_inicio_noite")
    }

    @Test fun vazio() {
        repo.apagarTeste()
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 9 * 60, animar = false) }
        foto("7_vazio")
    }
}
