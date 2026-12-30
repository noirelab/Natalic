package io.github.noirelab.natalic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Um jogo é uma pasta com a ROM, os saves e os dados. O nome da pasta é o SHA-256 da ROM. */
class Jogo(val pasta: File) {
    private val dados = lerPropriedades(File(pasta, "dados.properties"))
    val dadosGravados: Boolean get() = !dados.isEmpty
    val id: String get() = pasta.name
    val titulo: String get() = dados.getProperty("titulo") ?: "Sem nome"

    /** Vazio volta ao nome que o jogo tinha ao ser adicionado. */
    fun renomear(nome: String) {
        if (!dadosGravados) {
            // Dados perdidos: gravar só o nome faria a próxima importação achar que está tudo certo e não refazer o resto
            Rom.ler(rom)?.titulo?.let { dados.setProperty("titulo", it) }
            dados.setProperty("adicionadoEm", rom.lastModified().toString())
        }
        if (dados.getProperty("tituloOriginal") == null) dados.setProperty("tituloOriginal", titulo)
        dados.setProperty("titulo", nome.trim().ifEmpty { dados.getProperty("tituloOriginal") })
        dados.gravarEm(File(pasta, "dados.properties"))
    }

    val adicionadoEm: Long get() = dados.getProperty("adicionadoEm")?.toLongOrNull() ?: 0
    val jogadoEm: Long? get() = estado.lastModified().takeIf { it > 0 }

    val rom get() = File(pasta, "jogo.nds")
    val sram get() = File(pasta, "jogo.sav")
    val estado get() = File(pasta, "auto.estado")
    val tela get() = File(pasta, "auto.png")
    val icone get() = File(pasta, "icone.png")
    val capa get() = File(pasta, "capa.jpg")
    val momentos get() = File(pasta, "momentos")
    val layouts get() = File(pasta, "layouts.properties")

    /** Existe enquanto um estado automático está sendo aberto. Se sobrar, a última abertura derrubou o app. */
    val abrindoEstado get() = File(pasta, "abrindo")

    /** Arte de destaque: a capa escolhida pelo usuário ou a última tela jogada. */
    val imagem: File? get() = listOf(capa, tela).firstOrNull { it.exists() }
}

class Momento(val estado: File) {
    val quando: Long = estado.nameWithoutExtension.toLongOrNull() ?: 0
    val tela get() = File(estado.parentFile, "${estado.nameWithoutExtension}.png")
}

class FalhaImportacao(mensagem: String) : Exception(mensagem)

class Biblioteca(private val raiz: File) {
    constructor(context: Context) : this(File(context.filesDir, "jogos"))

    init {
        raiz.mkdirs()
    }

    /** Apaga cópias e exclusões interrompidas. Chamar uma vez, ao abrir o app, antes de qualquer importação. */
    fun limparRestos() {
        raiz.listFiles { f -> f.name.startsWith(".importando-") || f.name.startsWith(".excluindo-") }.orEmpty()
            .forEach { it.deleteRecursively() }
    }

    fun listar(): List<Jogo> = raiz.listFiles { f -> f.isDirectory && !f.name.startsWith(".") }.orEmpty()
        .map(::Jogo)
        .filter { it.rom.exists() }
        .sortedByDescending { it.jogadoEm ?: it.adicionadoEm }

    fun abrir(id: String): Jogo? =
        id.takeIf { it.matches(Regex("[0-9a-f]{64}")) }?.let { Jogo(File(raiz, it)) }?.takeIf { it.rom.exists() }

    fun importar(context: Context, uri: Uri): Jogo {
        val nome = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Jogo"
        val origem = context.contentResolver.openInputStream(uri) ?: throw FalhaImportacao("Não consegui abrir “$nome”.")
        return origem.use { importar(it, nome) }
    }

    fun importar(origem: InputStream, nome: String): Jogo {
        val provisoria = File(raiz, ".importando-${System.nanoTime()}").apply { mkdirs() }
        try {
            val novo = Jogo(provisoria)
            val id = copiar(origem, novo.rom, nome)
            val rom = Rom.ler(novo.rom)
                ?: throw FalhaImportacao("“$nome” não é um jogo de Nintendo DS válido. Se veio em .zip, extraia antes.")
            val destino = File(raiz, id)
            val existente = Jogo(destino)
            if (existente.dadosGravados) {
                // Mesmo jogo de novo: renova a ROM, que pode ter se perdido, e mantém os saves
                if (!novo.rom.renameTo(existente.rom)) throw FalhaImportacao("Não consegui guardar “$nome”.")
                return existente
            }

            val dados = File(provisoria, "dados.properties")
            Properties().apply {
                setProperty("titulo", rom.titulo ?: nome.substringBeforeLast('.'))
                setProperty("adicionadoEm", System.currentTimeMillis().toString())
            }.gravarEm(dados)
            rom.icone?.let { pixels ->
                val lado = Rom.LADO_ICONE
                gravarPng(novo.icone, Bitmap.createBitmap(pixels, lado, lado, Bitmap.Config.ARGB_8888))
            }
            // Uma pasta sem os dados pode ter saves, que não saem do lugar: só os arquivos novos entram nela.
            // Os dados vão por último, porque são eles que marcam a pasta como completa
            val guardou = if (destino.exists()) {
                listOf(novo.icone, novo.rom, dados).filter { it.exists() }.all { it.renameTo(File(destino, it.name)) }
            } else provisoria.renameTo(destino)
            if (!guardou) throw FalhaImportacao("Não consegui guardar “$nome”.")
            return Jogo(destino)
        } finally {
            provisoria.deleteRecursively()
        }
    }

    private fun copiar(origem: InputStream, destino: File, nome: String): String {
        val resumo = MessageDigest.getInstance("SHA-256")
        val bloco = ByteArray(256 * 1024)
        var total = 0L
        try {
            destino.outputStream().use { saida ->
                while (true) {
                    val lidos = origem.read(bloco)
                    if (lidos < 0) break
                    total += lidos
                    if (total > MAIOR_ROM) throw FalhaImportacao("“$nome” é grande demais para ser um jogo de DS.")
                    resumo.update(bloco, 0, lidos)
                    saida.write(bloco, 0, lidos)
                }
                saida.fd.sync()
            }
        } catch (erro: IOException) {
            val motivo = if (raiz.usableSpace < bloco.size * 4) "Falta espaço no celular" else "A leitura foi interrompida"
            throw FalhaImportacao("$motivo ao copiar “$nome”.").apply { initCause(erro) }
        }
        return resumo.digest().joinToString("") { "%02x".format(it) }
    }

    fun excluir(jogo: Jogo) {
        // Renomear primeiro: se o app fechar no meio, o jogo não reaparece incompleto
        val lixo = File(raiz, ".excluindo-${System.nanoTime()}")
        if (!jogo.pasta.renameTo(lixo)) throw IOException("não foi possível remover ${jogo.pasta}")
        lixo.deleteRecursively()
    }

    fun trocarCapa(context: Context, jogo: Jogo, uri: Uri) {
        val imagem = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val fator = MAIOR_CAPA.toFloat() / maxOf(info.size.width, info.size.height)
                if (fator < 1) {
                    decoder.setTargetSize(
                        (info.size.width * fator).toInt().coerceAtLeast(1),
                        (info.size.height * fator).toInt().coerceAtLeast(1),
                    )
                }
            }
        } else {
            fun decodificar(opcoes: BitmapFactory.Options) =
                (context.contentResolver.openInputStream(uri) ?: throw IOException("sem dados")).use { BitmapFactory.decodeStream(it, null, opcoes) }
            val opcoes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            decodificar(opcoes)
            opcoes.inSampleSize = (maxOf(opcoes.outWidth, opcoes.outHeight) / MAIOR_CAPA).coerceAtLeast(1)
            opcoes.inJustDecodeBounds = false
            decodificar(opcoes) ?: throw IOException("imagem inválida")
        }
        val saida = ByteArrayOutputStream()
        imagem.compress(Bitmap.CompressFormat.JPEG, 90, saida)
        gravarAtomico(jogo.capa, saida.toByteArray())
    }

    fun momentos(jogo: Jogo): List<Momento> =
        jogo.momentos.listFiles { f -> f.extension == "estado" }.orEmpty().map(::Momento).sortedByDescending { it.quando }

    private companion object {
        const val MAIOR_ROM = 512L * 1024 * 1024
        const val MAIOR_CAPA = 1280
    }
}

/** Grava em um arquivo temporário e troca no final: uma queda no meio nunca estraga o arquivo anterior. */
@Synchronized
fun gravarAtomico(destino: File, dados: ByteArray) {
    destino.parentFile?.mkdirs()
    val temporario = File(destino.path + ".tmp")
    FileOutputStream(temporario).use {
        it.write(dados)
        it.fd.sync()
    }
    if (!temporario.renameTo(destino)) throw IOException("não foi possível trocar $destino")
}

fun gravarPng(destino: File, imagem: Bitmap) {
    val saida = ByteArrayOutputStream()
    imagem.compress(Bitmap.CompressFormat.PNG, 100, saida)
    gravarAtomico(destino, saida.toByteArray())
}

/** Vazio quando o arquivo não existe ou se corrompeu: dados ilegíveis não podem impedir o app ou um jogo de abrir. */
fun lerPropriedades(arquivo: File): Properties {
    val dados = Properties()
    if (!arquivo.exists()) return dados
    try {
        arquivo.inputStream().use { dados.load(it) }
    } catch (erro: IllegalArgumentException) {
        android.util.Log.w("Natalic", "Dados ilegíveis em $arquivo", erro)
        dados.clear()
    }
    return dados
}

fun Properties.gravarEm(destino: File) {
    val saida = ByteArrayOutputStream()
    store(saida, null)
    gravarAtomico(destino, saida.toByteArray())
}

fun comprimir(dados: ByteArray): ByteArray =
    ByteArrayOutputStream().also { saida -> GZIPOutputStream(saida).use { it.write(dados) } }.toByteArray()

fun descomprimir(dados: ByteArray): ByteArray = GZIPInputStream(ByteArrayInputStream(dados)).use { it.readBytes() }
