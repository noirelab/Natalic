package io.github.noirelab.natalic

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Dados lidos de um arquivo .nds. [icone] tem 32 x 32 pixels ARGB, ou é nulo quando a ROM não traz banner. */
class DadosRom(val titulo: String?, val icone: IntArray?)

object Rom {
    const val LADO_ICONE = 32
    private const val TAMANHO_CABECALHO = 0x200
    private const val TAMANHO_BANNER = 0x840
    private const val TITULO_INGLES = 0x340

    /** Devolve nulo quando o arquivo não é uma ROM de DS íntegra. */
    fun ler(arquivo: File): DadosRom? = RandomAccessFile(arquivo, "r").use { rom ->
        if (rom.length() < TAMANHO_CABECALHO) return null
        val cabecalho = rom.trecho(0, TAMANHO_CABECALHO)
        val crcGravado = cabecalho.getShort(0x15E).toInt() and 0xFFFF
        if (crc16(cabecalho.array(), 0x15E) != crcGravado) return null

        // Um download cortado mantém o cabeçalho válido, mas perde o que vem depois
        if ((cabecalho.getInt(0x80).toLong() and 0xFFFFFFFFL) > rom.length()) return null
        for (campo in intArrayOf(0x20, 0x30)) {
            val inicio = cabecalho.getInt(campo).toLong() and 0xFFFFFFFFL
            val tamanho = cabecalho.getInt(campo + 0xC).toLong() and 0xFFFFFFFFL
            if (inicio + tamanho > rom.length()) return null
        }

        val banner = cabecalho.getInt(0x68).toLong() and 0xFFFFFFFFL
        if (banner == 0L || banner + TAMANHO_BANNER > rom.length()) return DadosRom(null, null)
        val dados = rom.trecho(banner, TAMANHO_BANNER)
        DadosRom(titulo(dados), icone(dados))
    }

    /** O banner traz título, subtítulo opcional e, na última linha, a produtora. */
    fun limparTitulo(bruto: String): String? {
        val linhas = bruto.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val semCreditos = linhas.filterNot { linha ->
            listOf("(c)", "©", "www.", "http", "devkitarm").any { linha.contains(it, ignoreCase = true) }
        }
        val uteis = when {
            semCreditos.size < linhas.size -> semCreditos
            linhas.size > 1 -> linhas.dropLast(1)
            else -> linhas
        }
        return uteis.joinToString(" ").ifBlank { null }
    }

    private fun titulo(banner: ByteBuffer): String? =
        limparTitulo(String(banner.array(), TITULO_INGLES, 0x100, Charsets.UTF_16LE).substringBefore('\u0000'))

    private fun icone(banner: ByteBuffer): IntArray {
        val paleta = IntArray(16) { i ->
            val cor = banner.getShort(0x220 + 2 * i).toInt()
            fun canal(desloca: Int) = (cor shr desloca and 31) * 255 / 31
            // A cor 0 é sempre transparente
            if (i == 0) 0 else (0xFF shl 24) or (canal(0) shl 16) or (canal(5) shl 8) or canal(10)
        }
        // 4 bits por pixel, em 16 blocos de 8 x 8
        return IntArray(LADO_ICONE * LADO_ICONE) { i ->
            val x = i % LADO_ICONE
            val y = i / LADO_ICONE
            val bloco = y / 8 * 4 + x / 8
            val par = banner.get(0x20 + bloco * 32 + y % 8 * 4 + x % 8 / 2).toInt()
            paleta[if (x % 2 == 0) par and 15 else par shr 4 and 15]
        }
    }

    private fun RandomAccessFile.trecho(posicao: Long, tamanho: Int): ByteBuffer {
        val bytes = ByteArray(tamanho)
        seek(posicao)
        readFully(bytes)
        return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    }

    private fun crc16(dados: ByteArray, ate: Int): Int {
        var crc = 0xFFFF
        for (i in 0 until ate) {
            crc = crc xor (dados[i].toInt() and 0xFF)
            repeat(8) { crc = if (crc and 1 != 0) crc shr 1 xor 0xA001 else crc shr 1 }
        }
        return crc
    }
}
