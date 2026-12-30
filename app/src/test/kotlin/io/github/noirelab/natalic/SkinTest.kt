package io.github.noirelab.natalic

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinTest {
    private val pasta: File = createTempDirectory("skins").toFile()

    @After
    fun limpar() {
        pasta.deleteRecursively()
    }

    private val retrato = """
        {"mappingSize": {"width": 400, "height": 800}, "assets": {"resizable": "fundo.pdf"},
         "extendedEdges": {"top": 4, "left": 4},
         "screens": [
           {"inputFrame": {"x": 0, "y": 0, "width": 256, "height": 192}, "outputFrame": {"x": 0, "y": 80, "width": 400, "height": 300}},
           {"inputFrame": {"x": 0, "y": 192, "width": 256, "height": 192}, "outputFrame": {"x": 100, "y": 400, "width": 200, "height": 150}}],
         "items": [
           {"inputs": ["a", "b"], "frame": {"x": 200, "y": 600, "width": 40, "height": 40}, "asset": {"normal": "a.pdf"}, "extendedEdges": {"left": 20}},
           {"inputs": {"up": "up", "down": "down", "left": "left", "right": "right"}, "frame": {"x": 0, "y": 600, "width": 100, "height": 100}},
           {"inputs": {"x": "touchScreenX", "y": "touchScreenY"}, "frame": {"x": 100, "y": 400, "width": 200, "height": 150}},
           {"inputs": ["menu"], "frame": {"x": 0, "y": 0, "width": 40, "height": 40}},
           {"inputs": ["flex"], "frame": {"x": 40, "y": 0, "width": 40, "height": 40}},
           {"inputs": ["x"]}]}"""

    private fun info(versoes: String, jogo: String = "public.aoshuang.game.ds") =
        """{"name": "Teste", "identifier": "t", "debug": false, "gameTypeIdentifier": "$jogo", "representations": $versoes}"""

    private val completa = info("""{"iphone": {"edgeToEdge": {"portrait": $retrato}}}""")

    private fun zip(vararg arquivos: Pair<String, ByteArray>) = ByteArrayOutputStream().also { saida ->
        ZipOutputStream(saida).use { zip ->
            for ((nome, dados) in arquivos) {
                zip.putNextEntry(ZipEntry(nome))
                zip.write(dados)
            }
        }
    }.toByteArray().inputStream()

    @Test
    fun `le telas, botoes e folgas`() {
        val versao = Skin.ler(completa).versao(deitado = false, tablet = false)!!
        assertEquals("fundo.pdf", versao.fundo)
        assertEquals(Rect(0f, 0.5f, 1f, 1f), versao.telas[1].origem)
        assertEquals(Rect(0.25f, 0.5f, 0.75f, 0.6875f), versao.telas[1].destino)
        // "flex" não tem função aqui e o último item não tem posição
        assertEquals(listOf(TipoItem.BOTAO, TipoItem.DIRECIONAL, TipoItem.TOQUE, TipoItem.BOTAO), versao.itens.map { it.tipo })
        val botao = versao.itens[0]
        assertEquals(setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B), botao.teclas)
        assertEquals(Rect(180 / 400f, 596 / 800f, 240 / 400f, 640 / 800f), botao.toque)
        assertEquals(AcaoSkin.MENU, versao.itens[3].acao)
    }

    @Test
    fun `usa a versao mais proxima e respeita a orientacao`() {
        val skin = Skin.ler(completa)
        assertNotNull(skin.versao(deitado = false, tablet = true))
        assertNull(skin.versao(deitado = true, tablet = false))
        val antiga = Skin.ler(info("""{"iphone": {"portrait": $retrato}}""", "com.rileytestut.delta.game.ds"))
        assertNotNull(antiga.versao(deitado = false, tablet = false))
    }

    @Test
    fun `encaixa sem distorcer`() {
        val versao = Skin.ler(completa).versao(deitado = false, tablet = false)!!
        assertEquals(Rect(0f, 100f, 1000f, 2100f), versao.encaixar(Size(1000f, 2200f)))
    }

    @Test
    fun `toque encontra botoes, direcional e tela na skin encaixada`() {
        val versao = Skin.ler(completa).versao(deitado = false, tablet = false)!!
        val encaixe = versao.encaixar(Size(400f, 880f))
        assertEquals(Rect(100f, 440f, 300f, 590f), versao.telaDeToque(encaixe))
        assertEquals(setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B), versao.teclasEm(encaixe, Offset(185f, 660f)))
        assertEquals(setOf(KeyEvent.KEYCODE_DPAD_UP), versao.teclasEm(encaixe, Offset(50f, 645f)))
        assertEquals(AcaoSkin.MENU, versao.itemEm(encaixe, Offset(10f, 50f))?.acao)
        assertEquals(emptySet<Int>(), versao.teclasEm(encaixe, Offset(200f, 500f)))
    }

    @Test
    fun `cada jogo segue a padrao ate ter a propria skin`() {
        val skins = ArquivosSkin(pasta)
        val id = skins.importar(zip("info.json" to completa.toByteArray()))
        val jogo = Jogo(File(pasta, "jogo").apply { mkdirs() })
        assertNull(skins.daVez(jogo, false))
        skins.escolher(null, false, id)
        assertEquals(id, skins.daVez(jogo, false)?.first)
        assertNull(skins.daVez(jogo, true))
        skins.escolher(jogo, false, SKIN_NATALIC)
        assertNull(skins.daVez(jogo, false))
        skins.escolher(jogo, false, null)
        assertEquals(id, skins.daVez(jogo, false)?.first)
        skins.excluir(id)
        assertNull(skins.daVez(jogo, false))
    }

    @Test
    fun `recusa arquivos que nao servem com mensagem para o usuario`() {
        val ruins = listOf(
            "texto".toByteArray().inputStream(),
            zip("outro.txt" to ByteArray(3)),
            zip("info.json" to "{".toByteArray()),
            zip("info.json" to info("{}").toByteArray()),
            zip("info.json" to info("""{"iphone": {"standard": {"portrait": $retrato}}}""", "public.aoshuang.game.gba").toByteArray()),
            zip("info.json" to completa.replace("\"width\": 400, \"height\": 800", "\"width\": 0, \"height\": 800").toByteArray()),
            zip("info.json" to ByteArray(3 * 1024 * 1024) { ' '.code.toByte() }),
        )
        val skins = ArquivosSkin(pasta)
        for ((i, ruim) in ruins.withIndex()) {
            val erro = runCatching { skins.importar(ruim) }.exceptionOrNull()
            assertTrue("caso $i: $erro", erro is SkinInvalida)
        }
        assertTrue(pasta.list()!!.isEmpty())
    }

    @Test
    fun `recusa medidas absurdas e json sem fim`() {
        fun recusa(json: String) = assertTrue(runCatching { Skin.ler(json) }.exceptionOrNull() is SkinInvalida)
        recusa(completa.replace("\"width\": 400, \"height\": 800", "\"width\": 0.001, \"height\": 800"))
        recusa(completa.replace("\"x\": 200, \"y\": 600", "\"x\": 3e38, \"y\": 600"))
        recusa("[".repeat(1_000_000))
        recusa("""{"representations": """ + "[".repeat(1_000_000))
    }

    @Test
    fun `importa, lista e exclui`() {
        val skins = ArquivosSkin(pasta)
        val id = skins.importar(zip("info.json" to completa.toByteArray()))
        assertEquals(id, skins.importar(zip("info.json" to completa.toByteArray())).takeIf { pasta.list()!!.size == 1 } ?: id)
        assertEquals("Teste", skins.abrir(id)!!.nome)
        assertNull(skins.abrir("../$id"))
        skins.excluir(id)
        assertTrue(skins.listar().isEmpty())
    }

    @Test
    fun `toda skin do app oferece as quatro acoes sem cobrir nada`() {
        for (nome in SKINS_EMBUTIDAS.values) for ((w, h) in listOf(412f to 915f, 412f to 892f, 360f to 780f)) for (deitado in listOf(false, true)) {
            val versao = ArquivosSkin(pasta).run { abrir(importar(File("src/main/assets/skins/$nome").inputStream()))!! }.versao(deitado, false)!!
            val tela = if (deitado) Size(h, w) else Size(w, h)
            val barra = barraDeAcoes(tela.width, deitado, versao.acoesQueFaltam)
            val encaixe = versao.encaixar(tela, barra)
            assertEquals(nome, ACOES, barra.map { it.acao }.toSet() + versao.itens.mapNotNull { it.acao })
            for (acao in barra) for (area in versao.telas.map { it.destino } + versao.itens.map { it.area }) {
                assertTrue("$nome $tela ${acao.acao}", !area.em(encaixe).overlaps(acao.area))
            }
            assertTrue(nome, encaixe.bottom <= tela.height + 0.1f)
        }
    }

    @Test
    fun `quem usava uma rosa antiga passa para a nova`() {
        val jogo = Jogo(File(pasta, "jogo").apply { mkdirs() })
        val skins = ArquivosSkin(pasta)
        skins.escolher(jogo, false, "89d8d4059b38fa44e5c00077a28477709fc3a93ab8b33c8596273bdec7794df4")
        assertEquals(SKINS_EMBUTIDAS.entries.first { it.value == "NATALIC_medio.manicskin" }.key, skins.escolhas(jogo)[false])
    }

    @Test
    fun `reconhece pixels sem a transparencia aplicada`() {
        assertTrue(semMultiplicar(intArrayOf(0x00FFFFFF)))
        assertTrue(!semMultiplicar(intArrayOf(0, 0x80808080.toInt(), 0xFFFFFFFF.toInt())))
    }

    /** Lê skins reais que não podem entrar no repositório: NATALIC_SKINS=/pasta ./gradlew testDebugUnitTest */
    @Test
    fun `le skins reais quando a pasta e informada`() {
        val reais = System.getenv("NATALIC_SKINS")?.let(::File)?.listFiles { f -> f.extension.endsWith("skin") }.orEmpty()
        for (arquivo in reais) {
            val skin = ArquivosSkin(pasta).run { abrir(arquivo.inputStream().use(::importar))!! }
            for (deitado in listOf(false, true)) {
                val versao = skin.versao(deitado, tablet = false)!!
                assertEquals(arquivo.name, 2, versao.telas.size)
                assertTrue(arquivo.name, versao.itens.flatMap { it.teclas }.toSet().size == 8)
                assertTrue(arquivo.name, versao.itens.any { it.acao == AcaoSkin.MENU } && versao.itens.any { it.tipo == TipoItem.DIRECIONAL })
            }
        }
    }

    @Test
    fun `recusa tema com proporcao absurda`() {
        fun tema(largura: Int, altura: Int) = """{"name":"T","gameTypeIdentifier":"public.aoshuang.game.ds",
            "representations":{"iphone":{"edgeToEdge":{"portrait":{"mappingSize":{"width":$largura,"height":$altura}}}}}}"""
        for ((w, h) in listOf(100_000 to 1, 1 to 100_000)) assertTrue(runCatching { Skin.ler(tema(w, h)) }.exceptionOrNull() is SkinInvalida)
        assertTrue(Skin.ler(tema(390, 844)).versao(deitado = false, tablet = false) != null)
    }
}
