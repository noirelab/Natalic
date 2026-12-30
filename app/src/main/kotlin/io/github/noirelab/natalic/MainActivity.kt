package io.github.noirelab.natalic

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val estado by viewModels<EstadoLauncher>()

    override fun onCreate(savedInstanceState: Bundle?) {
        val barras = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(barras, barras)
        super.onCreate(savedInstanceState)
        setContent { Launcher(estado, ::jogar) }
    }

    // O jogo roda em outro processo e muda a data, a tela e os saves enquanto o launcher está parado
    override fun onResume() {
        super.onResume()
        estado.recarregar()
    }

    private fun jogar(jogo: Jogo) {
        // SINGLE_TOP: dois toques rápidos não abrem o jogo duas vezes
        startActivity(JogoActivity.abrir(this, jogo).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}

/** Sobrevive à rotação, então uma importação em andamento também sobrevive. */
class EstadoLauncher(app: Application) : AndroidViewModel(app) {
    private val biblioteca = Biblioteca(app)
    private val arquivosSkin = ArquivosSkin(app)
    private val ajustes = ArquivoAjustes(app)

    /** Nulo até a primeira leitura terminar. */
    var jogos by mutableStateOf<List<Jogo>?>(null)
        private set

    /** Descrição do trabalho em andamento, ou nulo. */
    var ocupado by mutableStateOf<String?>(null)
        private set
    var erro by mutableStateOf<String?>(null)

    private var vibrarAtual by mutableStateOf(true)
    var vibrar: Boolean
        get() = vibrarAtual
        set(valor) {
            vibrarAtual = valor
            viewModelScope.launch {
                tentar("Não consegui guardar este ajuste.") { withContext(fila) { ajustes.mudar(ArquivoAjustes.VIBRACAO, valor) } }
            }
        }

    init {
        // Vem antes de qualquer importação porque a fila atende uma operação por vez
        viewModelScope.launch {
            withContext(fila) {
                biblioteca.limparRestos()
                arquivosSkin.limparRestos()
            }
            prepararSkins()
        }
    }

    fun recarregar() {
        viewModelScope.launch {
            ler()
            // O menu do jogo também muda estes dois
            tentar("Não consegui ler os ajustes.") {
                vibrarAtual = withContext(fila) { ajustes.ligado(ArquivoAjustes.VIBRACAO) }
                skinPadrao = withContext(fila) { arquivosSkin.escolhas(null) }
            }
        }
    }

    fun importar(uri: Uri) = trabalhar("Adicionando jogo", "Não consegui adicionar este jogo. Tente escolher o arquivo de novo.") {
        biblioteca.importar(getApplication<Application>(), uri)
    }

    fun trocarCapa(id: String, uri: Uri) = trabalhar("Trocando capa", "Não consegui usar esta imagem. Escolha outra.") {
        val jogo = biblioteca.abrir(id) ?: throw FalhaImportacao("Este jogo não está mais na biblioteca.")
        biblioteca.trocarCapa(getApplication<Application>(), jogo, uri)
    }

    fun renomear(id: String, nome: String) {
        viewModelScope.launch {
            tentar("Não consegui renomear o jogo. Tente de novo.") {
                withContext(fila) {
                    val jogo = biblioteca.abrir(id) ?: throw FalhaImportacao("Este jogo não está mais na biblioteca.")
                    jogo.renomear(nome)
                }
            }
            ler()
        }
    }

    fun excluir(jogo: Jogo) = trabalhar("Excluindo jogo", "Não consegui excluir o jogo. Tente de novo.") {
        biblioteca.excluir(jogo)
    }

    var skins by mutableStateOf(emptyList<Pair<String, Skin>>())
        private set

    /** A chave diz se é deitado. Sem valor, vale o visual do Natalic (na padrão) ou a padrão (no jogo). */
    var skinPadrao by mutableStateOf(emptyMap<Boolean, String>())
        private set
    var skinsDoJogo by mutableStateOf(emptyMap<Boolean, String>())
        private set

    private suspend fun prepararSkins() = tentar("Não consegui preparar os temas.") {
        withContext(fila) { arquivosSkin.instalarEmbutidas(getApplication<Application>()) }
        skins = withContext(fila) { arquivosSkin.listar() }
        skinPadrao = withContext(fila) { arquivosSkin.escolhas(null) }
    }

    fun abrirSkinsDo(jogo: Jogo) {
        skinsDoJogo = emptyMap()
        viewModelScope.launch {
            tentar("Não consegui ler o tema deste jogo.") { skinsDoJogo = withContext(fila) { arquivosSkin.escolhas(jogo) } }
        }
    }

    fun escolherSkin(jogo: Jogo?, deitado: Boolean, id: String?) {
        viewModelScope.launch {
            tentar("Não consegui guardar a escolha do tema.") {
                val novas = withContext(fila) {
                    arquivosSkin.escolher(jogo, deitado, id)
                    arquivosSkin.escolhas(jogo)
                }
                if (jogo == null) skinPadrao = novas else skinsDoJogo = novas
            }
        }
    }

    fun importarSkin(uri: Uri) = trabalhar("Adicionando tema", "Não consegui adicionar este tema. Tente escolher o arquivo de novo.") {
        arquivosSkin.importar(getApplication<Application>(), uri)
    }

    fun excluirSkin(id: String) = trabalhar("Excluindo tema", "Não consegui excluir o tema. Tente de novo.") { arquivosSkin.excluir(id) }

    /** Abre um seletor do sistema, que pode não existir em alguns aparelhos. */
    fun escolher(abrir: () -> Unit) {
        try {
            abrir()
        } catch (e: ActivityNotFoundException) {
            Log.w("Natalic", "seletor ausente", e)
            erro = "Este aparelho não tem um seletor de arquivos."
        }
    }

    private fun trabalhar(texto: String, falha: String, bloco: () -> Unit) {
        if (ocupado != null) return
        ocupado = texto
        viewModelScope.launch {
            tentar(falha) {
                withContext(fila) { bloco() }
                skins = withContext(fila) { arquivosSkin.listar() }
            }
            ler()
            ocupado = null
        }
    }

    private suspend fun ler() {
        tentar("Não consegui ler a biblioteca.") { jogos = withContext(fila) { biblioteca.listar() } }
        if (jogos == null) jogos = emptyList()
    }

    private suspend fun tentar(falha: String, bloco: suspend () -> Unit) {
        try {
            bloco()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Natalic", falha, e)
            erro = if (e is FalhaImportacao || e is SkinInvalida) e.message else falha
        }
    }

    private companion object {
        /**
         * Uma operação por vez: uma listagem antiga nunca chega depois de uma mais nova. Vale para o processo inteiro,
         * porque uma cópia continua depois de a tela fechar, e a limpeza da próxima abertura precisa esperar por ela.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        val fila = Dispatchers.IO.limitedParallelism(1)
    }
}
