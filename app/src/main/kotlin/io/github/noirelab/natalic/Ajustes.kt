package io.github.noirelab.natalic

import android.content.Context
import java.io.File
import java.util.Properties

/**
 * Preferências do app. Ficam em um arquivo próprio porque o jogo roda em outro processo, e
 * SharedPreferences guarda uma cópia em cada um: a mais antiga apagaria a mudança da outra.
 */
class ArquivoAjustes(private val arquivo: File) {
    constructor(context: Context) : this(File(context.filesDir, "ajustes.properties"))

    private fun ler() = Properties().apply { if (arquivo.exists()) arquivo.inputStream().use { load(it) } }

    fun ligado(chave: String): Boolean = ler().getProperty(chave) != "nao"

    fun mudar(chave: String, ligado: Boolean) = ler().apply { setProperty(chave, if (ligado) "sim" else "nao") }.gravarEm(arquivo)

    companion object {
        const val VIBRACAO = "vibracao"
        const val SOM = "som"
        const val HD = "imagem_hd"
    }
}
