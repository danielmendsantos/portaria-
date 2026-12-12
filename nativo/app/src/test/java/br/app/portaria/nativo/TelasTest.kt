package br.app.portaria.nativo

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import br.app.portaria.nativo.dados.Repo
import br.app.portaria.nativo.pixel.Arte
import br.app.portaria.nativo.pixel.Paletas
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
        assertEquals(14, repo.pessoas.size)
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
        rule.onNodeWithText("ENTRADA").performClick(); foto("2_entrada")
        rule.onNodeWithText("SAÍDA").performClick(); foto("3_saida")
        rule.onNodeWithText("CADASTRAR").performClick(); foto("4_cadastro")
        rule.onNodeWithText("MONTAR").performClick(); foto("5_cadastro_montar")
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
