package io.github.noirelab.natalic

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NucleoTest {
    private val pasta: File = createTempDirectory("natalic").toFile()
    private val demo = javaClass.getResource("/motmot.nds")!!.readBytes()

    @After
    fun limpar() {
        pasta.deleteRecursively()
    }

    private fun arquivo(dados: ByteArray) = File(pasta, "rom.nds").apply { writeBytes(dados) }

    @Test
    fun `le titulo e icone da rom`() {
        val rom = Rom.ler(arquivo(demo))!!
        assertEquals("MOT MOT MOTUS", rom.titulo)
        assertEquals(0, rom.icone!![31])
        assertTrue(rom.icone.count { it != 0 } > 300)
    }

    @Test
    fun `recusa arquivo vazio, corrompido ou cortado`() {
        assertNull(Rom.ler(arquivo(ByteArray(0))))
        assertNull(Rom.ler(arquivo(ByteArray(4096) { 7 })))
        assertNull(Rom.ler(arquivo(demo.copyOf(demo.size / 10))))
        assertNull(Rom.ler(arquivo(demo.copyOf().also { it[0x20] = 99 })))
        assertNull(Rom.ler(arquivo(demo.copyOf(demo.size - 100))))
    }

    @Test
    fun `titulo descarta a produtora e mantem o subtitulo`() {
        assertEquals("Jogo", Rom.limparTitulo("Jogo\nProdutora"))
        assertEquals("Jogo Subtítulo", Rom.limparTitulo("Jogo\nSubtítulo\nProdutora"))
        assertEquals("Jogo", Rom.limparTitulo("Jogo"))
        assertNull(Rom.limparTitulo("  \n "))
        assertEquals("meujogo", Rom.limparTitulo("meujogo\nbuilt with devkitARM\nhttp://devkitpro.org"))
    }

    @Test
    fun `gravacao atomica substitui e nao deixa temporario`() {
        val save = File(pasta, "jogo.sav")
        gravarAtomico(save, byteArrayOf(1, 2, 3))
        gravarAtomico(save, byteArrayOf(9))
        assertArrayEquals(byteArrayOf(9), save.readBytes())
        assertEquals(listOf("jogo.sav"), pasta.list()!!.toList())
    }

    @Test
    fun `compressao preserva o estado`() {
        val estado = ByteArray(500_000) { (it % 7).toByte() }
        assertArrayEquals(estado, descomprimir(comprimir(estado)))
    }

    @Test
    fun `importacao recusada nao deixa restos nem aparece na lista`() {
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        val erro = runCatching { biblioteca.importar(ByteArray(9000).inputStream(), "ruim.nds") }.exceptionOrNull()
        assertTrue(erro is FalhaImportacao)
        assertTrue(File(pasta, "jogos").list()!!.isEmpty())
        assertTrue(biblioteca.listar().isEmpty())
    }

    @Test
    fun `abrir so aceita identificador valido`() {
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        assertNull(biblioteca.abrir("../../segredo"))
        assertNull(biblioteca.abrir("a".repeat(64)))
        File(pasta, "jogos/${"a".repeat(64)}").mkdirs()
        File(pasta, "jogos/${"a".repeat(64)}/jogo.nds").writeBytes(demo)
        assertNotNull(biblioteca.abrir("a".repeat(64)))
    }

    @Test
    fun `importar de novo recupera a rom e mantem os saves`() {
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        val jogo = Jogo(File(pasta, "jogos/${sha(demo)}"))
        jogo.pasta.mkdirs()
        File(jogo.pasta, "dados.properties").writeText("titulo=Demo")
        jogo.sram.writeBytes(byteArrayOf(1, 2))
        jogo.rom.writeBytes(demo.copyOf(10))
        val volta = biblioteca.importar(demo.inputStream(), "demo.nds")
        assertArrayEquals(demo, volta.rom.readBytes())
        assertArrayEquals(byteArrayOf(1, 2), volta.sram.readBytes())
        assertEquals(1, biblioteca.listar().size)
    }

    /** Sem banner, porque o ícone precisa do Bitmap do Android. */
    private fun romSemBanner() = demo.copyOf().also {
        it.fill(0, 0x68, 0x6C)
        val crc = crc16(it, 0x15E)
        it[0x15E] = crc.toByte()
        it[0x15F] = (crc shr 8).toByte()
    }

    @Test
    fun `importacao que falha no meio nao tira os saves do lugar`() {
        val rom = romSemBanner()
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        val jogo = Jogo(File(pasta, "jogos/${sha(rom)}"))
        jogo.momentos.mkdirs()
        File(jogo.momentos, "5.estado").writeBytes(byteArrayOf(3))
        jogo.sram.writeBytes(byteArrayOf(1, 2))
        // Uma pasta com conteúdo no lugar da ROM faz a troca falhar
        File(jogo.rom, "x").mkdirs()
        assertTrue(runCatching { biblioteca.importar(rom.inputStream(), "Demo.nds") }.exceptionOrNull() is FalhaImportacao)
        assertArrayEquals(byteArrayOf(1, 2), jogo.sram.readBytes())
        assertEquals(1, biblioteca.momentos(jogo).size)
        assertFalse(Jogo(jogo.pasta).dadosGravados)
    }

    @Test
    fun `importar jogo com dados corrompidos mantem os saves`() {
        val rom = romSemBanner()
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        val jogo = Jogo(File(pasta, "jogos/${sha(rom)}"))
        jogo.momentos.mkdirs()
        File(jogo.momentos, "5.estado").writeBytes(byteArrayOf(3))
        File(jogo.pasta, "dados.properties").writeText("titulo=\\u12")
        jogo.sram.writeBytes(byteArrayOf(1, 2))
        jogo.rom.writeBytes(rom.copyOf(10))
        val volta = biblioteca.importar(rom.inputStream(), "Demo.nds")
        assertEquals("Demo", volta.titulo)
        assertArrayEquals(rom, volta.rom.readBytes())
        assertArrayEquals(byteArrayOf(1, 2), volta.sram.readBytes())
        assertEquals(1, biblioteca.momentos(volta).size)
        assertEquals(listOf(volta.id), File(pasta, "jogos").list()!!.toList())
    }

    private fun crc16(dados: ByteArray, ate: Int) = (0 until ate).fold(0xFFFF) { crc, i ->
        (0 until 8).fold(crc xor (dados[i].toInt() and 0xFF)) { c, _ -> if (c and 1 != 0) c shr 1 xor 0xA001 else c shr 1 }
    }

    @Test
    fun `ajustes corrompidos voltam ao padrao`() {
        val arquivo = File(pasta, "ajustes.properties").apply { writeText("som=\\u12") }
        val ajustes = ArquivoAjustes(arquivo)
        assertTrue(ajustes.ligado(ArquivoAjustes.SOM))
        ajustes.mudar(ArquivoAjustes.SOM, false)
        assertFalse(ajustes.ligado(ArquivoAjustes.SOM))
    }

    @Test
    fun `resto de importacao de tema e apagado sem tocar no resto`() {
        val skins = ArquivosSkin(pasta)
        File(pasta, "importando123.tmp").writeBytes(ByteArray(9))
        File(pasta, "${"a".repeat(64)}.skin").writeBytes(ByteArray(9))
        File(pasta, "skins.properties").writeText("em_pe=natalic")
        skins.limparRestos()
        assertEquals(setOf("${"a".repeat(64)}.skin", "skins.properties"), pasta.list()!!.toSet())
    }

    @Test
    fun `renomear sobrevive a nova importacao e vazio volta ao original`() {
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        val id = sha(demo)
        File(pasta, "jogos/$id").mkdirs()
        File(pasta, "jogos/$id/jogo.nds").writeBytes(demo)
        File(pasta, "jogos/$id/dados.properties").writeText("titulo=Demo\nadicionadoEm=7")
        biblioteca.abrir(id)!!.renomear("  Pokémon: Ação = 1 ")
        assertEquals("Pokémon: Ação = 1", biblioteca.importar(demo.inputStream(), "demo.nds").titulo)
        biblioteca.abrir(id)!!.renomear("Outro")
        biblioteca.abrir(id)!!.renomear("  ")
        assertEquals("Demo", biblioteca.abrir(id)!!.titulo)
        assertEquals(7, biblioteca.abrir(id)!!.adicionadoEm)
    }

    @Test
    fun `renomear jogo com dados perdidos recupera titulo e data`() {
        val pastaDoJogo = File(pasta, "jogos/${sha(demo)}").apply { mkdirs() }
        File(pastaDoJogo, "jogo.nds").writeBytes(demo)
        Jogo(pastaDoJogo).renomear("Outro")
        assertEquals("Outro", Jogo(pastaDoJogo).titulo)
        assertTrue(Jogo(pastaDoJogo).adicionadoEm > 0)
        Jogo(pastaDoJogo).renomear("")
        assertEquals("MOT MOT MOTUS", Jogo(pastaDoJogo).titulo)
    }

    @Test
    fun `restos de importacao interrompida sao apagados`() {
        val biblioteca = Biblioteca(File(pasta, "jogos"))
        File(pasta, "jogos/.importando-1").mkdirs()
        File(pasta, "jogos/.importando-1/jogo.nds").writeBytes(demo)
        biblioteca.limparRestos()
        assertTrue(File(pasta, "jogos").list()!!.isEmpty())
    }

    private fun sha(dados: ByteArray) =
        java.security.MessageDigest.getInstance("SHA-256").digest(dados).joinToString("") { "%02x".format(it) }

    @Test
    fun `tocar dentro de um botao aciona so ele`() {
        for ((w, h) in listOf(360f to 780f, 412f to 915f, 780f to 360f, 915f to 412f)) for (telas in Telas.entries) {
            val d = disposicao(w, h, Rect.Zero, telas)
            for (b in d.botoes) for (x in listOf(0.1f, 0.5f, 0.9f)) for (y in listOf(0.05f, 0.5f, 0.95f)) {
                val ponto = Offset(b.area.left + b.area.width * x, b.area.top + b.area.height * y)
                assertEquals("$w x $h $telas ${b.rotulo}", setOf(b.tecla), d.teclasEm(ponto))
            }
        }
    }

    @Test
    fun `controles nunca se sobrepoem nem saem da tela`() {
        val tamanhos = listOf(360f to 780f, 412f to 915f, 393f to 873f, 780f to 360f, 915f to 412f, 1280f to 800f)
        for ((w, h) in tamanhos) for (telas in Telas.entries) {
            val margem = if (h > w) Rect(0f, 32f, 0f, 0f) else Rect(32f, 0f, 0f, 0f)
            val d = disposicao(w, h, margem, telas)
            val areas = d.botoes.map { it.rotulo to it.area } + ("direcional" to d.direcional) + d.acoes.map { it.acao.name to it.area }
            val caso = "$w x $h $telas"
            for ((i, a) in areas.withIndex()) {
                val r = a.second
                assertTrue("$caso ${a.first} fora: $r", r.left >= 0 && r.top >= 0 && r.right <= w && r.bottom <= h)
                for (b in areas.drop(i + 1)) assertFalse("$caso ${a.first} e ${b.first}", r.deflate(0.5f).overlaps(b.second.deflate(0.5f)))
            }
            assertFalse("$caso direcional sobre o jogo", d.direcional.overlaps(d.jogo))
        }
    }

    @Test
    fun `foco deixa o vao livre para os botoes do meio`() {
        assertEquals("hybrid-bottom", Telas.FOCO.valor)
        val d = disposicao(915f, 412f, Rect(32f, 0f, 0f, 0f), Telas.FOCO)
        val toque = telaDeToque(d.jogo, Telas.FOCO)
        // A tela de cima tem metade do tamanho e fica no alto, à direita da tela de toque
        val menor = Rect(toque.right, toque.top, d.jogo.right, toque.center.y)
        val meio = d.botoes.filter { it.rotulo.length > 1 }.map { it.area }
        for (area in meio) {
            assertFalse("$area sobre a tela menor", area.overlaps(menor))
            assertFalse("$area sobre a tela de toque", area.overlaps(toque))
        }
    }

    @Test
    fun `tela de toque acompanha a disposicao`() {
        val jogo = Rect(0f, 32f, 400f, 632f)
        assertEquals(Rect(0f, 332f, 400f, 632f), telaDeToque(jogo, Telas.EM_PE))
        assertEquals(Rect(0f, 182f, 400f, 482f), telaDeToque(jogo, Telas.SO_TOQUE))
        assertEquals(Rect(200f, 257f, 400f, 407f), telaDeToque(jogo, Telas.LADO_A_LADO))
    }

    @Test
    fun `ajustes comecam ligados e guardam cada mudanca`() {
        val ajustes = ArquivoAjustes(File(pasta, "ajustes.properties"))
        assertTrue(ajustes.ligado(ArquivoAjustes.SOM))
        ajustes.mudar(ArquivoAjustes.SOM, false)
        ajustes.mudar(ArquivoAjustes.VIBRACAO, true)
        assertFalse(ajustes.ligado(ArquivoAjustes.SOM))
        assertTrue(ajustes.ligado(ArquivoAjustes.VIBRACAO))
    }

    @Test
    fun `direcional cobre oito direcoes e tem centro neutro`() {
        val area = Rect(0f, 0f, 150f, 150f)
        assertEquals(emptySet<Int>(), direcoes(area, Offset(76f, 74f)))
        assertEquals(setOf(KeyEvent.KEYCODE_DPAD_UP), direcoes(area, Offset(75f, 5f)))
        assertEquals(setOf(KeyEvent.KEYCODE_DPAD_LEFT), direcoes(area, Offset(5f, 80f)))
        assertEquals(setOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT), direcoes(area, Offset(140f, 140f)))
        assertEquals(setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT), direcoes(area, Offset(10f, 10f)))
    }
}
