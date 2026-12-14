package br.app.portaria.nativo

import br.app.portaria.nativo.dados.Nomes
import br.app.portaria.nativo.ui.FotoNomes
import br.app.portaria.nativo.pixel.Som
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import br.app.portaria.nativo.dados.Repo
import android.graphics.Bitmap
import br.app.portaria.nativo.pixel.Arte
import br.app.portaria.nativo.pixel.Avatar
import br.app.portaria.nativo.pixel.Cena
import br.app.portaria.nativo.pixel.Dentro
import br.app.portaria.nativo.pixel.Predio
import br.app.portaria.nativo.pixel.Esperando
import br.app.portaria.nativo.pixel.Guarita
import br.app.portaria.nativo.pixel.Saida
import br.app.portaria.nativo.pixel.Rua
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
import org.robolectric.shadows.ShadowTrace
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
        ShadowTrace.reset() // o Robolectric guarda todo rastro de desenho e lota a memória
        rule.onRoot().captureRoboImage("build/telas/$nome.png")
    }

    @Test fun arte() {
        assertNotNull(Arte.img("cena/sala.png"))
        assertNotNull(Arte.img("cena/fora.png"))
        assertNotNull(Arte.img("lpc/body/bodies/male/walk.png"))
        assertNotNull(Arte.img("boneco/base.png"))
        assertNotNull(Arte.img("boneco/cab_curto_liso.png"))
        assertEquals(5, Avatar.PELES.size)
    }

    @Test fun dados() {
        assertEquals(14, repo.pessoas.size)
        assertEquals(3, repo.dentro().size)
        assertEquals(2, repo.saidasHoje().size)
        val p = repo.pessoas.last()
        assertTrue(repo.entrar(p) != null)
        assertTrue(repo.entrar(p) == null) // não entra duas vezes
        assertTrue(repo.sair(p.id) != null)
        // quem já saiu hoje não volta para o início no mesmo dia; no dia seguinte volta todo mundo
        assertTrue(p.id in repo.entrouHoje())
        assertTrue(repo.entrar(p) == null)
        val antes = repo.agora
        repo.agora = { antes() + 86_400_000L }
        assertTrue(repo.entrouHoje().isEmpty())
        assertEquals(0, repo.dentro().size)
        assertTrue(repo.entrar(p) != null)
        repo.agora = antes
        repo.apagarTeste()
        assertEquals(0, repo.pessoas.size)
    }

    @Test fun relatorio() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val d0 = br.app.portaria.nativo.dados.inicioDoDia(repo.agora())
        val ls = br.app.portaria.nativo.dados.Relatorio.linhas(repo, d0, d0 + 86_400_000L)
        assertEquals(5, ls.size)
        assertEquals(2, ls.count { it.saida.isNotEmpty() })
        // desenha a folha numa imagem (o Robolectric não gera PDF de verdade) para conferir
        val R = br.app.portaria.nativo.dados.Relatorio
        val bm = Bitmap.createBitmap(R.PW * 2, R.PH * 2, Bitmap.Config.ARGB_8888)
        bm.eraseColor(android.graphics.Color.WHITE)
        R.desenha(ctx, repo, d0, d0 + 86_400_000L, false, repo.agora(), { n ->
            android.graphics.Canvas(bm).apply { if (n > 1) drawColor(android.graphics.Color.WHITE); scale(2f, 2f) }
        })
        File("build/telas").mkdirs()
        File("build/telas/relatorio_folha_do_dia.png").outputStream().use { bm.compress(Bitmap.CompressFormat.PNG, 100, it) }
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 15 * 60 + 40, animar = false) }
        rule.onNodeWithText("AJUSTES").performClick(); foto("16a_ajustes")
        rule.onNodeWithTag("ajustes_pdf").performClick(); foto("16_relatorio")
        rule.onNodeWithTag("gerar_pdf").performClick(); foto("17_relatorio_gerado")
        rule.onNodeWithTag("rel_mes").performClick(); foto("18_relatorio_mes")
    }

    @Test fun telasDia() {
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 15 * 60 + 40, animar = false) }
        foto("1_inicio")
        rule.onNodeWithTag("letra_G").performClick(); foto("1b_inicio_letra_g")
        rule.onNodeWithTag("letra_todos").performClick()
        rule.onNodeWithText("ENTRADA").performClick(); foto("2_entrada")
        rule.onNodeWithText("SAÍDA").performClick(); foto("3_saida")
        rule.onNodeWithText("CADASTRAR").performClick(); foto("4_cadastro")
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
        // portão vazio no início: ninguém esperando na calçada
        assertTrue(g.rua.atores.none { it.papel == "espera" })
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
        // de moto, com carona na garupa (vem da direita)
        val garupa = fora.filter { it.carro == null }[1].let { Esperando(it.id, it.av, null) }
        g.entra("moto1", Avatar.aleatorio(false), "moto:vermelho", listOf(garupa.id to garupa.av))
        roda(g, 1.5f); salva(g, "c7b_carona_indo")
        roda(g, 9f); salva(g, "c7c_moto_chegando")
        roda(g, 25f)
        assertTrue(g.rua.atores.none { it.id == garupa.id })
        assertTrue(g.rua.vagas.any { it?.first == "moto1" })
        // DESFAZER: a moto sai do pátio pelo portão e vai embora
        g.volta("moto1", Avatar.aleatorio(false), "moto:vermelho", false, listOf(garupa.id to garupa.av))
        roda(g, 5f); salva(g, "c8a_desfazer_moto")
        roda(g, 30f)
        assertTrue(g.rua.vagas.none { it?.first == "moto1" })
        assertTrue(g.rua.atores.none { it.papel == "espera" })
        // DESFAZER de quem entrou a pé e já está lá dentro: sai pela porta, o portão abre e vai embora pela direita
        val pe3 = fora.filter { it.carro == null }[2].let { Esperando(it.id, it.av, null) }
        g.entra(pe3.id, pe3.av, null)
        roda(g, 25f)
        assertTrue(g.rua.atores.none { it.id == pe3.id })
        g.volta(pe3.id, pe3.av, null, true)
        roda(g, 3.5f); salva(g, "c8b_desfazer_voltando")
        roda(g, 30f)
        assertTrue(g.rua.atores.none { it.id == pe3.id && !it.fim })
        salva(g, "c8_noite", 22 * 60)
    }

    @Test fun cenaPredio() {
        val e = Predio()
        // 70 pessoas no QTH: ficam espalhadas pelos andares
        val muitos = (0 until 70).map { i -> Dentro("p$i", Avatar.aleatorio(i % 3 == 0), i % 7 == 0) }
        e.sync(muitos)
        roda(e, 2f)
        val total = (0 until e.andares.size).sumOf { e.quantos(it) }
        assertEquals(70, total)
        for (i in e.andares.indices) assertTrue("andar $i vazio", e.quantos(i) > 0)
        roda(e, 60f)
        // na oficina de geradores só tem homem
        val ofi = e.andares.first { it.soHomens }
        assertTrue(ofi.gente.none { it.av?.fem == true && !it.fim })
        for (i in e.andares.indices) { e.vaiPara(i, animado = false); salva(e, "c9_andar_${i + 1}_${e.andares[i].id}") }
        // alguém passando pela portinha
        e.vaiPara(0, animado = false)
        var achou = false
        for (k in 0 until 4000) {
            e.passo(0.05f)
            val i = e.andares.indexOfFirst { it.abertura > .6f && it.gente.any { a -> a.papel == "porta" } }
            if (i >= 0) { e.vaiPara(i, animado = false); salva(e, "c10_porta_abrindo"); achou = true; break }
        }
        assertTrue(achou)
        // as portas grandes da troca de andar
        e.vaiPara(e.atual + 1); roda(e, .5f); salva(e, "c11_troca_de_andar")
        roda(e, 1f)
        // de noite no pátio
        // no pátio só ficam os carros de quem entrou (aqui: um carro e uma moto)
        e.carros = listOf("azul", "moto:vermelho")
        e.vaiPara(4, animado = false); salva(e, "c9b_patio_dois_carros")
        e.vaiPara(4, animado = false); salva(e, "c12_patio_noite", 21 * 60)
        // quem sai da empresa atravessa até a porta da frente (de qualquer andar) e só então avisa que saiu
        val saidos = HashSet<String>()
        e.saiu = { saidos.add(it) }
        val longe = muitos.take(10).first { d -> e.andares.indexOfFirst { an -> an.gente.any { it.id == d.id } } > 0 }.id
        e.sync(muitos.drop(10))
        assertTrue(saidos.isEmpty())
        var passou = false
        for (k in 0 until 2400) { e.passo(0.05f); if (e.andares[0].gente.any { it.id == longe }) passou = true }
        assertTrue("$longe não passou pelo escritório", passou)
        for (i in 0 until 10) assertTrue(e.andares.all { an -> an.gente.none { it.id == "p$i" } })
        assertTrue(saidos.containsAll((0 until 10).map { "p$it" }))
        // quem entra só aparece lá dentro quando chega na porta do prédio
        val novo = Dentro("novo", Avatar.aleatorio(false), false)
        e.aCaminho.add("novo"); e.sync(muitos.drop(10) + novo)
        assertTrue(!e.temGente("novo"))
        e.chegou("novo")
        assertTrue(e.andares[0].gente.any { it.id == "novo" })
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
        s.sync(listOf(ps[1].id to "branco", "m1" to "moto:azul"))
        roda(s, .2f)
        s.sai("m1", Avatar.aleatorio(true), "moto:azul", Avatar.aleatorio(false))
        roda(s, 6.5f); salva(s, "c16_saida_moto")
        roda(s, 30f)
        assertTrue(s.rua.atores.isEmpty())
    }

    /** Todo mundo foi embora: uns 5 segundos depois o controlador apaga a luz; quando alguém chega, acende de novo. */
    @Test fun luzDaGuarita() {
        val g = Guarita()
        g.sync(emptyList(), emptyList())
        g.todosSairam = true
        roda(g, 4f); assertTrue(g.luzAcesa)
        roda(g, 3.2f); salva(g, "c19_apagando_a_luz")
        roda(g, 6f); assertTrue(!g.luzAcesa)
        salva(g, "c20_guarita_luz_apagada", 22 * 60); salva(g, "c20b_guarita_luz_apagada_dia")
        g.todosSairam = false
        g.entra("x", Avatar.aleatorio(true), null)
        roda(g, 6f); assertTrue(g.luzAcesa)
    }

    /** A mesma saída de carro aparece igual na tela inicial e na tela de saída: mesma vaga, mesmo lado, pessoas entrando no carro. */
    @Test fun saidaIgualNasDuasTelas() {
        val g = Guarita(); val s = Saida()
        val lista = listOf("c1" to "azul", "c2" to "vermelho")
        g.sync(emptyList(), lista); s.sync(lista, g.rua)
        assertEquals(g.rua.vagaDe("c1"), s.rua.vagaDe("c1"))
        val mot = Avatar.aleatorio(false); val car = listOf(Avatar.aleatorio(true))
        g.sai("c1", mot, "azul", caronas = car, esquerda = true); s.sai("c1", mot, "azul", caronas = car, esquerda = true)
        roda(g, 2f); roda(s, 2f)
        // motorista e carona saindo do prédio a pé, o carro ainda parado na vaga
        for (r in listOf(g.rua, s.rua)) {
            assertTrue(r.atores.any { it.id == "c1" && it.carro == null })
            assertTrue(r.atores.any { it.id == "c1#c1" })
            assertTrue(r.vagaDe("c1") >= 0)
        }
        salva(s, "c17_saida_entrando_no_carro")
        roda(g, 6f); roda(s, 6f); salva(s, "c18_saida_carro_de_re")
        var xg = 0f; var xs = 0f
        for (k in 0 until 600) {
            g.passo(.05f); s.passo(.05f)
            g.rua.ator("c1")?.let { xg = it.x }; s.rua.ator("c1")?.let { xs = it.x }
        }
        // os dois foram embora pela esquerda
        assertTrue("guarita $xg", xg < Rua.GX); assertTrue("saida $xs", xs < Rua.GX)
    }

    /** Entra de carro com uma carona e depois sai: a carona já vem marcada na saída. */
    @Test fun carona() {
        val agora = System.currentTimeMillis() + 60_000   // um minuto depois de quem já entrou
        repo.agora = { agora }
        val bruno = repo.pessoas.first { it.nome == "Fábio Nunes" }   // tem carro e ainda não entrou hoje
        val gabi = repo.pessoas.first { it.nome == "Gabi Torres" }
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 15 * 60 + 40, animar = false) }
        rule.onAllNodesWithText("ENTRAR")[0].performClick()          // Fábio (tem carro)
        foto("8_como_chegou")
        rule.onNodeWithText("DE CARRO", substring = true).performClick()
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithTag("carona_${gabi.id}").performClick()
        rule.mainClock.advanceTimeBy(100)
        foto("9_carona_entrada")
        rule.onNodeWithText("ENTRAR + 1 CARONA").performClick()
        rule.mainClock.advanceTimeBy(300)
        assertTrue(repo.estaDentro(bruno.id))
        assertEquals(listOf(gabi.id), repo.caronasDe(bruno.id).map { it.pid })
        rule.onNodeWithText("SAÍDA").performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onAllNodesWithText("SAIR")[0].performClick()            // Bruno
        foto("10_carona_saida")
        rule.onNodeWithText("SAIR + 1 CARONA").performClick()
        rule.mainClock.advanceTimeBy(300)
        assertTrue(!repo.estaDentro(bruno.id) && !repo.estaDentro(gabi.id))
        assertEquals(bruno.id, repo.saidasHoje().first { it.pid == gabi.id }.saiuCom)
    }

    /** Toca na sala: ela abre grande; toca numa câmera e depois no controlador para trocar o visual. */
    @Test fun guaritaCamerasPersonagem() {
        rule.mainClock.autoAdvance = false
        rule.setContent { App(repo, minutoFixo = 15 * 60 + 40, animar = false) }
        rule.onNodeWithTag("abrir_sala").performClick()
        foto("11_guarita_aberta")
        rule.onNodeWithTag("camera_0").performClick()
        foto("12_camera")
        rule.onNodeWithText("PRÓXIMA ▶").performClick()
        foto("13_camera_2")
        // voltando da primeira câmera cai nas câmeras do prédio (pátio, geradores...)
        rule.onNodeWithText("◀ ANTERIOR").performClick()
        rule.onNodeWithText("◀ ANTERIOR").performClick()
        foto("13b_camera_patio")
        rule.onNodeWithText("◀ ANTERIOR").performClick()
        foto("13c_camera_geradores")
        rule.onNodeWithText("VOLTAR").performClick()
        rule.mainClock.advanceTimeBy(200)
        // visual salvo com jaqueta e cabelo topete: aparece marcado na tela do personagem e na guarita
        repo.controlador = repo.controlador.copy(cabelo = "topete", casaco = "jaqueta", corCasaco = 2)
        repo.salvar()
        rule.onNodeWithTag("controlador").performClick()
        foto("14_personagem")
        ShadowTrace.reset()
        rule.onNodeWithTag("fechar_personagem").performClick()
        rule.mainClock.advanceTimeBy(200)
        assertEquals("jaqueta", repo.controlador.casaco)
        foto("15_guarita_com_visual_novo")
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

    /** Os sons tocam na hora certa, e só a cena que está na tela faz barulho. */
    @Test fun sons() {
        val g = Guarita(); val s = Saida()
        g.sync(emptyList(), emptyList()); s.sync(emptyList(), g.rua)
        Som.historico.clear(); Som.ouvindo = g
        g.entra("m1", Avatar.aleatorio(false), "azul")
        g.entra("p1", Avatar.aleatorio(true), "moto:preto")
        roda(g, 50f)   // um de cada vez pelo portão
        val h = Som.historico.toList()
        for (n in listOf("carro_chega", "moto_chega", "botao", "portao_abre", "portao_fecha", "carro_estaciona", "moto_estaciona", "porta"))
            assertTrue("faltou $n em $h", n in h)
        assertTrue(h.indexOf("botao") < h.indexOf("portao_abre"))
        Som.historico.clear()
        g.sai("m1", Avatar.aleatorio(false), "azul"); s.sai("m1", Avatar.aleatorio(false), "azul")
        roda(g, 30f); roda(s, 30f)
        val h2 = Som.historico.toList()
        assertTrue("$h2", h2.count { it == "carro_liga" } == 1 && h2.count { it == "carro_sai" } == 1)
        assertTrue(h2.indexOf("carro_liga") < h2.indexOf("carro_sai"))
        Som.ouvindo = null
    }

    /** Quem vai a pé entra e sai pelo portãozinho social (o controlador libera pelo botão da mesa, sentado). */
    @Test fun portaoSocial() {
        val g = Guarita(); val s = Saida()
        g.sync(emptyList(), listOf("c1" to "azul")); s.sync(listOf("c1" to "azul"), g.rua)
        Som.historico.clear(); Som.ouvindo = g
        g.entra("pe1", Avatar.aleatorio(true), null)
        var abriuCarro = false; var passouX = -1f; var foto1 = false; var foto2 = false
        for (k in 0 until 500) {
            g.passo(.05f)
            if (g.rua.abertura > 0f) abriuCarro = true
            val a = g.rua.ator("pe1")
            if (a != null && a.y in 118f..122f && passouX < 0f) passouX = a.x
            if (!foto1 && g.rua.querSocial && g.rua.socialLiberado) { foto1 = true; salva(g, "c21_social_liberando") }
            if (!foto2 && g.rua.social > .9f) { foto2 = true; salva(g, "c22_social_aberto") }
        }
        assertTrue("o portão dos carros não abre para quem está a pé", !abriuCarro)
        assertTrue("passou em $passouX", passouX in Rua.S0.toFloat()..Rua.S1.toFloat())
        assertTrue(g.rua.social == 0f)   // a pessoa fechou
        val h = Som.historico.toList()
        for (n in listOf("botao_mesa", "trava", "social_abre", "social_fecha")) assertTrue("faltou $n em $h", n in h)
        assertTrue("botao" !in h && "portao_abre" !in h)
        // saindo a pé pela tela de saída: a trava solta sozinha
        Som.ouvindo = s
        s.sai("pe2", Avatar.aleatorio(false), null, esquerda = true)
        var abriu = false
        for (k in 0 until 400) { s.passo(.05f); if (s.rua.social > .9f) { if (!abriu) salva(s, "c23_saida_social"); abriu = true }; if (s.rua.abertura > 0f) abriuCarro = true }
        assertTrue(abriu && !abriuCarro)
        Som.ouvindo = null
    }

    /** A parte de fora muda com a hora: madrugada, amanhecer, dia, entardecer e noite. */
    @Test fun horariosDoDia() {
        val g = Guarita()
        g.sync(emptyList(), listOf("c1" to "azul", "c2" to "vermelho"))
        roda(g, 1f)
        salva(g, "t1_madrugada_0300", 3 * 60); salva(g, "t2_amanhecer_0600", 6 * 60)
        salva(g, "t3_dia_1200", 12 * 60); salva(g, "t4_entardecer_1730", 17 * 60 + 30); salva(g, "t5_noite_2100", 21 * 60)
    }

    /** Lê os nomes de uma lista fotografada (o texto que o OCR devolve). */
    @Test fun nomesDaFoto() {
        val lido = "LISTA DE PRESENÇA\n1. JOÃO DA SILVA\n2 - maria aparecida souza\nAssinatura\n3) Pedro Henrique  ____\n12/05/2026\nMaria Aparecida Souza\n"
        val n = Nomes.extrai(lido)
        assertEquals(listOf("João da Silva", "Maria Aparecida Souza", "Pedro Henrique"), n)
        assertTrue(Nomes.mulher("Maria Aparecida Souza")); assertTrue(!Nomes.mulher("João da Silva"))
    }

    @Test fun telaFotoNomes() {
        rule.setContent { FotoNomes(repo, onFechar = {}, iniciais = listOf("Carla Mendes", "Rafael Lima", "Daniel")) }
        foto("f1_cadastro_por_foto")
    }

    /** Ninguém passa por dentro de ninguém: carro, moto e quem está a pé (devolve a primeira batida, ou null). */
    private fun batida(r: Rua): String? {
        val vis = r.atores.filter { !it.fim && it.alpha >= .5f }
        for (i in vis.indices) for (j in i + 1 until vis.size) {
            val a = vis[i]; val b = vis[j]
            if (a.carro == null && b.carro == null) continue
            if (a.id.substringBefore('#') == b.id.substringBefore('#')) continue
            val ca = Rua.caixa(a, a.x, a.y); val cb = Rua.caixa(b, b.x, b.y)
            // 1 pixel de folga
            val ia = floatArrayOf(ca[0] + 1, ca[1] + 1, ca[2] - 1, ca[3] - 1)
            if (Rua.bate(ia, cb)) return "${a.id}(${a.x.toInt()},${a.y.toInt()}) x ${b.id}(${b.x.toInt()},${b.y.toInt()})"
        }
        return null
    }

    /** Carro, moto e gente a pé entrando e saindo ao mesmo tempo: ninguém atravessa ninguém e todo mundo chega. */
    @Test fun colisoesNaRua() {
        val g = Guarita(); val s = Saida()
        g.sync(emptyList(), listOf("c1" to "azul", "c2" to "vermelho")); s.sync(listOf("c1" to "azul", "c2" to "vermelho"), g.rua)
        // vagas: carro nunca fica encostado em outro carro/moto
        for (r in listOf(g.rua, s.rua)) for (v in 0 until 7) {
            val a = r.vagas[v]; val b = r.vagas[v + 1]
            if (a != null && b != null && v / 4 == (v + 1) / 4) assertTrue("vagas $v e ${v + 1}", !Rua.bate(Rua.caixaVaga(v, a.second), Rua.caixaVaga(v + 1, b.second)))
        }
        val chegaram = HashSet<String>(); g.chegou = { chegaram.add(it) }
        // todos juntos: um carro, uma pessoa a pé e uma moto entrando; um carro saindo
        g.entra("car", Avatar.aleatorio(false), "prata")
        g.entra("pe", Avatar.aleatorio(true), null)
        g.entra("mot", Avatar.aleatorio(false), "moto:preto")
        g.sai("c1", Avatar.aleatorio(false), "azul", esquerda = true)
        var esperou = false; var foto = false
        for (k in 0 until 2400) {
            g.passo(.05f)
            batida(g.rua)?.let { throw AssertionError("bateu no quadro $k: $it") }
            val p = g.rua.ator("pe")
            if (p != null && p.esperandoPor != null) { esperou = true; if (!foto && g.rua.ator("car")?.let { it.y < 200f } == true) { foto = true; salva(g, "c24_pedestre_espera_o_carro") } }
        }
        assertTrue("a pessoa a pé esperou o veículo passar", esperou)
        assertTrue("chegaram: $chegaram", chegaram.containsAll(listOf("car", "pe", "mot")))
        assertTrue(g.rua.atores.none { it.id == "c1" })
        assertTrue(g.rua.vagaDe("car") >= 0 && g.rua.vagaDe("mot") >= 0)
        // vagas continuam sem carro encostado em carro
        for (v in 0 until 7) {
            val a = g.rua.vagas[v]; val b = g.rua.vagas[v + 1]
            if (a != null && b != null && v / 4 == (v + 1) / 4) assertTrue("vagas $v e ${v + 1}", !Rua.bate(Rua.caixaVaga(v, a.second), Rua.caixaVaga(v + 1, b.second)))
        }
        // tela de saída: carro e moto saindo juntos com gente a pé saindo
        s.sync(listOf("c2" to "vermelho", "m9" to "moto:azul"), g.rua)
        s.sai("c2", Avatar.aleatorio(false), "vermelho")
        s.sai("m9", Avatar.aleatorio(true), "moto:azul", esquerda = true)
        s.sai("pe9", Avatar.aleatorio(false), null)
        var foto2 = false
        for (k in 0 until 2400) {
            s.passo(.05f)
            batida(s.rua)?.let { throw AssertionError("saída: bateu no quadro $k: $it") }
            if (!foto2 && s.rua.atores.count { it.carro != null && it.alpha > .5f } >= 2) { foto2 = true; salva(s, "c25_saida_carro_e_moto") }
        }
        assertTrue(s.rua.atores.isEmpty())
    }

    /** O controlador anda pela guarita sem atravessar os móveis e sem a cabeça passar por cima da TV. */
    @Test fun colisoesNaGuarita() {
        val g = Guarita()
        g.sync(emptyList(), emptyList())
        val tv = g.tv()
        var n = 0
        for (k in 0 until 12000) {
            g.passo(.05f)
            // de vez em quando chega alguém (ele larga o que estiver fazendo para abrir)
            if (k % 1700 == 900) g.entra("p$k", Avatar.aleatorio(k % 2 == 0), if (k % 3 == 0) "azul" else null)
            if (g.guardaSentado) continue
            n++
            val x = g.guardaX; val y = g.guardaY
            val pe = floatArrayOf(x - 4f, y - 3f, x + 4f, y + 1f)
            for (m in Guarita.MOVEIS) assertTrue("pés em ($x,$y) dentro de ${m.toList()}", !Rua.bate(pe, floatArrayOf(m[0].toFloat(), m[1].toFloat(), m[2].toFloat(), m[3].toFloat())))
            val cabeca = floatArrayOf(x - 8f, y - 50f, x + 8f, y - 36f)
            assertTrue("cabeça em ($x,$y) na TV", !Rua.bate(cabeca, floatArrayOf(tv[0].toFloat(), tv[1].toFloat(), (tv[0] + tv[2]).toFloat(), (tv[1] + tv[3]).toFloat())))
        }
        assertTrue("ele andou", n > 200)
    }

    /** Ninguém na empresa: as luzes de dentro apagam (de dia meio escuro, de noite bem escuro); alguém chega e acendem. */
    @Test fun luzesDoPredio() {
        val e = Predio(); val g = Guarita(); g.rua.predio = e
        e.sync(listOf(Dentro("a", Avatar.aleatorio(false), false)))
        roda(e, 4f); assertEquals(1f, e.luz)
        e.vaiPara(0, animado = false); salva(e, "l1_escritorio_aceso_dia", 14 * 60)
        e.sync(emptyList())
        roda(e, 150f); assertTrue(e.vazio); assertEquals(0f, e.luz)
        salva(e, "l2_escritorio_apagado_dia", 14 * 60); salva(e, "l3_escritorio_apagado_noite", 22 * 60)
        e.vaiPara(1, animado = false); salva(e, "l4_refeitorio_apagado_noite", 22 * 60)
        e.vaiPara(4, animado = false); salva(e, "l5_patio_predio_apagado_noite", 22 * 60)
        salva(g, "l6_guarita_predio_apagado_noite", 22 * 60)
        e.aCaminho.add("b"); e.sync(listOf(Dentro("b", Avatar.aleatorio(true), false))); e.chegou("b")
        roda(e, 1f); assertEquals(1f, e.luz)
    }

    /** Vários veículos seguidos: o portão abre uma vez só e fica aberto; quem está a pé atravessa assim que eles passam o portão. */
    @Test fun filaNoPortao() {
        val g = Guarita()
        g.sync(emptyList(), emptyList())
        Som.historico.clear(); Som.ouvindo = g
        g.entra("v1", Avatar.aleatorio(false), "azul")
        g.entra("pe", Avatar.aleatorio(true), null)
        g.entra("v2", Avatar.aleatorio(false), "moto:vermelho")
        g.entra("v3", Avatar.aleatorio(true), "verde")
        var atravessou = -1; var estacionaram = -1; var foto = false
        for (k in 0 until 2400) {
            g.passo(.05f)
            batida(g.rua)?.let { throw AssertionError("bateu no quadro $k: $it") }
            val p = g.rua.ator("pe")
            if (atravessou < 0 && p != null && p.x < Rua.GX - 30f) atravessou = k
            if (estacionaram < 0 && listOf("v1", "v2", "v3").all { g.rua.vagaDe(it) >= 0 }) estacionaram = k
            if (!foto && g.rua.ator("v2")?.let { it.y < Rua.FY && it.y > 100f } == true) { foto = true; salva(g, "c26_fila_no_portao") }
        }
        val h = Som.historico.toList()
        assertEquals("o controlador aperta o botão uma vez só: $h", 1, h.count { it == "botao" })
        assertEquals("o portão abre uma vez só: $h", 1, h.count { it == "portao_abre" })
        assertTrue("todos estacionaram", estacionaram > 0)
        assertTrue("a pessoa atravessou ($atravessou) antes de todos estacionarem ($estacionaram)", atravessou in 0 until estacionaram)
        Som.ouvindo = null
    }
}
