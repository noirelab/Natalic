package io.github.noirelab.natalic

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Bundle
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.ImmersiveMode
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.session.LibretroDroidSession
import com.swordfish.libretrodroid.session.ScreenRegion
import com.swordfish.libretrodroid.session.SessionConfig
import com.swordfish.libretrodroid.session.SessionState
import java.io.File
import java.io.IOException
import java.util.Properties
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Decisões que a tela pede ao jogador antes de agir. */
sealed interface Pergunta {
    data object Reiniciar : Pergunta
    data object SairSemSalvar : Pergunta
    class Abrir(val momento: Momento) : Pergunta
    class Excluir(val momento: Momento) : Pergunta
}

/** Confirmação que some sozinha. Os outros avisos esperam o jogador ler. */
internal const val MOMENTO_SALVO = "Momento salvo."

class JogoActivity : ComponentActivity() {
    private val sessao = LibretroDroidSession

    /**
     * Tudo que lê ou grava progresso passa por [operar], uma operação por vez e sempre fora da thread
     * principal. Assim onStop e [encerrar] podem esperar o fim das gravações sem travar.
     */
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val trava = Mutex()
    private var relogio: Job? = null

    lateinit var superficie: SurfaceView
        private set
    var jogo by mutableStateOf<Jogo?>(null)
        private set
    var erro by mutableStateOf<String?>(null)
        private set
    var aviso by mutableStateOf<String?>(null)
    var pergunta by mutableStateOf<Pergunta?>(null)

    /** Já dá para jogar: o core abriu e o progresso foi restaurado. */
    var pronta by mutableStateOf(false)
        private set

    /** O core está de pé e aceita pedidos. */
    @Volatile private var viva = false
    var pausado by mutableStateOf(true)
        private set
    var salvoEm by mutableStateOf<Long?>(null)
        private set
    var momentos by mutableStateOf(emptyList<Momento>())
        private set
    var velocidade by mutableIntStateOf(1)
        private set

    /** Último quadro, mostrado atrás da pausa. */
    var captura by mutableStateOf<ImageBitmap?>(null)
        private set
    private var arte: Bitmap? = null

    /** Skin que vale em cada orientação, com o identificador. Sem ela, o jogo usa o visual do Natalic. */
    private var skins by mutableStateOf(emptyMap<Boolean, Pair<String, VersaoSkin>>())

    /** Temas instalados, lidos quando o menu os mostra. */
    var temas by mutableStateOf(emptyList<Pair<String, Skin>>())
        private set

    /** Orientações em que este jogo tem um tema só dele. */
    var temaProprio by mutableStateOf(emptySet<Boolean>())
        private set

    fun skin(deitado: Boolean) = skins[deitado]

    /** Disposição escolhida para cada orientação: a chave diz se o celular está deitado. */
    private val layouts = mutableStateMapOf(false to Telas.EM_PE, true to Telas.FOCO)
    private var telasNoCore = Telas.EM_PE

    /** O jogo andou desde a última gravação completa. */
    @Volatile private var sujo = false
    @Volatile private var sramGravada: ByteArray? = null
    @Volatile private var falhaDaSramAvisada = false

    private val ajustes by lazy { ArquivoAjustes(this) }
    var vibrar by mutableStateOf(true)
        private set
    var som by mutableStateOf(true)
        private set
    var hd by mutableStateOf(true)
        private set
    private var teclasDoToque = emptySet<Int>()
    private var teclasFisicas = emptySet<Int>()
    private var teclasDosEixos = emptySet<Int>()
    var apertadas by mutableStateOf(emptySet<Int>())
        private set
    var usandoControle by mutableStateOf(false)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        esconderBarras()
        superficie = SurfaceView(this)
        setContent { TelaJogo(this) }

        // A sessão do core é única no processo: a tela anterior termina de gravar e solta antes
        dona?.encerrar()
        dona = this
        val aberto = intent.getStringExtra("jogo")?.let { Biblioteca(this).abrir(it) }
        jogo = aberto
        if (aberto == null) erro = "Este jogo não está mais na sua biblioteca." else lifecycleScope.launch { abrir(aberto) }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) esconderBarras() else soltarTudo()
    }

    override fun onPause() {
        pausar()
        super.onPause()
    }

    override fun onStop() {
        // Depois de onStop o sistema pode matar o processo sem avisar
        esperarGravacoes()
        super.onStop()
    }

    override fun onDestroy() {
        if (dona === this) encerrar()
        super.onDestroy()
    }

    private fun esconderBarras() = WindowCompat.getInsetsController(window, window.decorView).run {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
    }

    // Sessão

    private suspend fun abrir(jogo: Jogo) {
        val nucleo = File(jogo.pasta, "nucleo")
        val sram = try {
            withContext(Dispatchers.IO) {
                nucleo.mkdirs()
                lerLayouts(jogo)
                lerSkins(jogo)
                vibrar = ajustes.ligado(ArquivoAjustes.VIBRACAO)
                som = ajustes.ligado(ArquivoAjustes.SOM)
                hd = temHd && ajustes.ligado(ArquivoAjustes.HD)
                salvoEm = jogo.jogadoEm
                momentos = Biblioteca(this@JogoActivity).momentos(jogo)
                if (jogo.sram.exists()) jogo.sram.readBytes() else null
            }
        } catch (falha: IOException) {
            Log.e(TAG, "leitura dos dados do jogo", falha)
            // Abrir sem o save faria o jogo gravar um vazio por cima dele
            erro = "Não consegui ler o save deste jogo. Nada foi alterado."
            return
        }
        if (dona !== this) return

        // A sessão guarda estes valores entre um jogo e outro
        sessao.frameSpeed = 1
        sessao.audioEnabled = som
        telasNoCore = telas(resources.configuration.run { screenWidthDp > screenHeightDp })
        sessao.create(
            SessionConfig(
                coreFilePath = "libmelondsds.so",
                game = SessionConfig.GameSource.Path(jogo.rom.absolutePath),
                systemDirectory = filesDir.absolutePath,
                savesDirectory = nucleo.absolutePath,
                variables = arrayOf(
                    // O core também sabe voltar para software sozinho, mas aí a biblioteca já espera a imagem na GPU
                    Variable("melonds_render_mode", if (temHd) "opengl" else "software"),
                    resolucao(),
                    Variable("melonds_touch_mode", "touch"),
                    Variable("melonds_number_of_screen_layouts", "1"),
                    // No Foco, a tela menor mostra só a de cima
                    Variable("melonds_hybrid_small_screen", "one"),
                    Variable(VARIAVEL_TELAS, telasNoCore.valor),
                ),
                rumbleEventsEnabled = false,
                immersiveMode = ImmersiveMode(blurBrightness = 0.16f),
                glesVersion = SessionConfig.GlesVersion.GLES_3,
                refreshRate = ContextCompat.getDisplayOrDefault(this).refreshRate,
            ),
            initialSram = sram?.takeIf { it.isNotEmpty() },
        )

        val estado = sessao.state.first { it !is SessionState.Initializing }
        if (dona !== this) return
        if (estado !is SessionState.Ready) {
            Log.e(TAG, "abertura de ${jogo.id}", (estado as? SessionState.Failed)?.error)
            erro = "O arquivo pode estar danificado ou não ser compatível. Seus saves não foram alterados."
            return
        }
        // Depois de o core abrir, senão a superfície o derruba. E antes de a superfície entrar na tela
        // (quando [pronta] muda): ligada já criada, ela trava o vídeo ao girar.
        sessao.attach(superficie)
        lifecycleScope.launch {
            val falha = sessao.state.first { it is SessionState.Failed } as SessionState.Failed
            Log.e(TAG, "o core parou", falha.error)
            viva = false
            pronta = false
            relogio?.cancel()
            telaLigada(false)
            erro = "O jogo parou de funcionar. O último progresso gravado foi mantido."
        }

        viva = true
        operar("Não consegui abrir o ponto automático.") { restaurar(jogo, sram) }.join()
        if (erro != null || !viva) return
        pronta = true
        continuar()
    }

    /** Roda antes do primeiro quadro, enquanto o core ainda não tocou na SRAM recebida. */
    private suspend fun restaurar(jogo: Jogo, sram: ByteArray?) {
        val recebida = sessao.serializeSRAM()
        sramGravada = recebida
        if (sram != null && sram.isNotEmpty() && !comecaCom(recebida, sram)) {
            // O core recusou o save: sai do caminho, porque o jogo vai gravar outro no lugar
            if (!jogo.sram.renameTo(File(jogo.pasta, "jogo.recusado-${jogo.sram.lastModified()}.sav"))) {
                erro = "O save deste jogo não foi aceito e não consegui guardar uma cópia. Nada foi alterado."
                return
            }
            aviso = "O emulador não aceitou o save deste jogo. Guardei o arquivo à parte, sem apagar nada."
        }
        if (sessao.serializeState().isEmpty()) {
            erro = "O emulador não conseguiu iniciar este jogo. O arquivo pode estar criptografado ou não ser compatível. Seus saves não foram alterados."
            return
        }

        if (!jogo.estado.exists()) return
        if (jogo.abrindoEstado.exists()) {
            estadoViraMomento(jogo)
            jogo.abrindoEstado.delete()
            aviso = "O último ponto automático fechou o app. Abri pelo save do jogo e guardei o ponto em Momentos salvos."
            return
        }
        if (jogo.sram.lastModified() > jogo.estado.lastModified()) {
            // Restaurar um estado mais velho que o save desfaria o que o jogador salvou dentro do jogo
            estadoViraMomento(jogo)
            aviso = "Abri pelo save mais recente do jogo. O ponto automático, mais antigo, está em Momentos salvos."
            return
        }

        jogo.abrindoEstado.createNewFile()
        val aceito = try {
            sessao.unserializeState(descomprimir(jogo.estado.readBytes()))
        } catch (falha: IOException) {
            Log.e(TAG, "estado automático ilegível", falha)
            false
        }
        if (aceito) return // conferir() apaga o marcador quando o jogo estiver andando
        jogo.estado.renameTo(File(jogo.pasta, "auto.recusado"))
        jogo.abrindoEstado.delete()
        // O core pode ter lido parte do estado: recomeça limpo, com a SRAM do início
        sessao.reset()
        if (recebida.isNotEmpty()) sessao.unserializeSRAM(recebida)
        aviso = "Não consegui abrir o ponto automático. O jogo começou pelo último save feito dentro dele."
    }

    private fun estadoViraMomento(jogo: Jogo) {
        val momento = Momento(File(jogo.momentos, "${jogo.estado.lastModified()}.estado"))
        jogo.momentos.mkdirs()
        if (!jogo.estado.renameTo(momento.estado)) throw IOException("não foi possível guardar o estado automático")
        if (jogo.tela.exists()) jogo.tela.copyTo(momento.tela, overwrite = true)
        momentos = Biblioteca(this).momentos(jogo)
    }

    fun continuar() {
        if (!pronta || !pausado || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        pergunta = null
        captura = null
        sujo = true
        pausado = false
        telaLigada(true)
        sessao.start()
        relogio = lifecycleScope.launch {
            while (true) {
                delay(INTERVALO_DA_SRAM)
                conferir().join()
            }
        }
    }

    fun pausar() {
        if (pausado || !pronta) return
        soltarTudo()
        relogio?.cancel()
        sessao.stop()
        pausado = true
        telaLigada(false)
        salvar()
    }

    private fun telaLigada(ligada: Boolean) =
        if (ligada) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

    fun sair(semSalvar: Boolean = false) {
        lifecycleScope.launch {
            escopo.coroutineContext.job.children.toList().joinAll()
            if (sujo && viva && !semSalvar) {
                salvar().join()
                if (sujo) {
                    pergunta = Pergunta.SairSemSalvar
                    return@launch
                }
            }
            encerrar()
            finish()
        }
    }

    private fun esperarGravacoes() = runBlocking { escopo.coroutineContext.job.children.toList().joinAll() }

    private fun encerrar() {
        relogio?.cancel()
        esperarGravacoes()
        viva = false
        pronta = false
        sessao.detach()
        sessao.destroy()
        dona = null
    }

    // Progresso

    private fun operar(falha: String, bloco: suspend (Jogo) -> Unit): Job = escopo.launch {
        trava.withLock {
            val jogo = jogo
            if (jogo == null || !viva) return@withLock
            try {
                // Se o core parar no meio, a resposta nunca chega: o limite evita prender a saída do app
                withTimeout(LIMITE_DA_OPERACAO) { bloco(jogo) }
            } catch (motivo: Exception) {
                Log.e(TAG, falha, motivo)
                aviso = falha
            }
        }
    }

    private fun conferir() = operar("Não consegui conferir o save do jogo.") { jogo ->
        try {
            gravarSram(jogo)
            falhaDaSramAvisada = false
        } catch (motivo: IOException) {
            // Tenta de novo a cada volta, mas avisa uma vez só
            Log.e(TAG, "gravação da SRAM", motivo)
            if (!falhaDaSramAvisada) aviso = SEM_ESPACO
            falhaDaSramAvisada = true
        }
        jogo.abrindoEstado.delete()
    }

    private fun salvar(): Job {
        val telasDoQuadro = telasNoCore
        return operar(SEM_ESPACO) { jogo ->
            // A SRAM vai antes: o estado precisa ser o mais novo dos dois para valer na próxima abertura
            gravarSram(jogo)
            fotografar(telasDoQuadro)
            gravarAtomico(jogo.estado, comprimir(estadoAtual()))
            salvoEm = System.currentTimeMillis()
            sujo = false
            if (aviso == SEM_ESPACO) aviso = null
            jogo.abrindoEstado.delete()
            arte?.let { gravarPng(jogo.tela, it) }
        }
    }

    private suspend fun gravarSram(jogo: Jogo) {
        val atual = sessao.serializeSRAM()
        if (atual.isEmpty() || atual.contentEquals(sramGravada)) return
        gravarAtomico(jogo.sram, atual)
        sramGravada = atual
    }

    private suspend fun estadoAtual(): ByteArray =
        sessao.serializeState().also { if (it.isEmpty()) throw IOException("o core não gerou o estado") }

    private suspend fun fotografar(telas: Telas) {
        arte = null
        val quadro = try {
            sessao.takeScreenshot(LADO_DA_CAPTURA, LADO_DA_CAPTURA)
        } catch (motivo: IllegalStateException) {
            // Sem a imagem o progresso ainda é gravado
            Log.w(TAG, "captura da tela", motivo)
            return
        }
        if (pausado) captura = quadro.asImageBitmap()
        val area = telas.destaque
        arte = Bitmap.createBitmap(
            quadro,
            (area.left * quadro.width).toInt(), (area.top * quadro.height).toInt(),
            (area.width * quadro.width).toInt(), (area.height * quadro.height).toInt(),
        )
    }

    /** Velocidade a que o jogo volta quando o dedo solta o botão de acelerar. */
    private var antesDeSegurar: Int? = null

    /** Botões especiais das skins. [apertou] é falso quando o dedo solta. */
    fun acionar(acao: AcaoSkin, apertou: Boolean) {
        if (acao == AcaoSkin.ACELERAR) {
            if (apertou && antesDeSegurar == null) {
                antesDeSegurar = velocidade
                mudarVelocidade(maxOf(velocidade, VELOCIDADE_RAPIDA))
            } else if (!apertou) {
                antesDeSegurar?.let(::mudarVelocidade)
                antesDeSegurar = null
            }
            return
        }
        if (!apertou) return
        when (acao) {
            AcaoSkin.MENU -> pausar()
            AcaoSkin.ALTERNAR_VELOCIDADE -> mudarVelocidade(if (velocidade == 1) VELOCIDADE_RAPIDA else 1)
            AcaoSkin.SALVAR -> {
                val telasDoQuadro = telasNoCore
                operar(SEM_ESPACO) {
                    fotografar(telasDoQuadro)
                    guardarMomento(it)
                    aviso = MOMENTO_SALVO
                }
            }
            // Abrir troca o progresso atual, então passa pela mesma pergunta da pausa
            AcaoSkin.CARREGAR -> momentos.firstOrNull()?.let {
                pausar()
                pergunta = Pergunta.Abrir(it)
            } ?: run { aviso = "Ainda não há momentos salvos." }
            AcaoSkin.ACELERAR -> Unit
        }
    }

    fun salvarMomento() = operar(SEM_ESPACO) { guardarMomento(it) }

    private suspend fun guardarMomento(jogo: Jogo) {
        val momento = Momento(File(jogo.momentos, "${System.currentTimeMillis()}.estado"))
        gravarAtomico(momento.estado, comprimir(estadoAtual()))
        momentos = Biblioteca(this).momentos(jogo)
        arte?.let { gravarPng(momento.tela, it) }
        momentos = Biblioteca(this).momentos(jogo)
    }

    fun carregar(momento: Momento) = operar("Não consegui abrir este momento. O jogo continua de onde estava.") {
        val anterior = estadoAtual()
        val novo = descomprimir(momento.estado.readBytes())
        if (!sessao.unserializeState(novo)) {
            sessao.unserializeState(anterior)
            throw IOException("estado recusado: ${momento.estado.name}")
        }
        runOnUiThread { continuar() }
    }

    fun excluir(momento: Momento) = operar("Não consegui excluir este momento.") { jogo ->
        if (!momento.estado.delete()) throw IOException("não foi possível excluir ${momento.estado.name}")
        momento.tela.delete()
        momentos = Biblioteca(this).momentos(jogo)
    }

    fun reiniciar() = operar("Não consegui reiniciar o jogo.") {
        sessao.reset()
        runOnUiThread { continuar() }
    }

    /** O áudio acelerado só ficaria mais agudo, porque a biblioteca não corrige o tom: melhor o silêncio. */
    fun mudarVelocidade(nova: Int) {
        velocidade = nova
        sessao.frameSpeed = nova
        sessao.audioEnabled = som && nova == 1
    }

    fun alternarSom() {
        som = !som
        sessao.audioEnabled = som && velocidade == 1
        guardarAjuste(ArquivoAjustes.SOM, som)
    }

    fun alternarVibracao() {
        vibrar = !vibrar
        guardarAjuste(ArquivoAjustes.VIBRACAO, vibrar)
    }

    /** O renderizador em alta resolução precisa de OpenGL ES 3.2. */
    private val temHd by lazy { getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion >= 0x30002 }

    fun alternarHd() {
        if (!temHd) {
            aviso = "Este aparelho não tem o recurso gráfico que o HD exige."
            return
        }
        hd = !hd
        operar("Não consegui trocar a resolução.") { sessao.updateVariables(resolucao()) }
        guardarAjuste(ArquivoAjustes.HD, hd)
    }

    /** Em 4x cada tela do DS tem 1024 pontos de largura, perto dos 1080 de um celular em pé. */
    private fun resolucao() = Variable("melonds_opengl_resolution", if (hd) "4" else "1")

    private fun guardarAjuste(chave: String, ligado: Boolean) = operar("Não consegui guardar este ajuste.") { ajustes.mudar(chave, ligado) }

    fun lerTemas() = operar("Não consegui ler os temas.") { temas = ArquivosSkin(this).listar() }

    /** Com [soNesteJogo], os outros jogos continuam como estão. Sem, o tema vira o padrão e este jogo passa a segui-lo. */
    fun escolherTema(deitado: Boolean, id: String, soNesteJogo: Boolean) = operar("Não consegui guardar a escolha do tema.") { jogo ->
        val arquivos = ArquivosSkin(this)
        if (!soNesteJogo) arquivos.escolher(null, deitado, id)
        arquivos.escolher(jogo, deitado, id.takeIf { soNesteJogo })
        lerSkins(jogo)
    }

    // Telas

    /** A skin recorta cada tela do quadro empilhado, então só funciona com ele. */
    fun telas(deitado: Boolean): Telas = if (skins[deitado] != null) Telas.EM_PE else layouts.getValue(deitado)

    private fun lerSkins(jogo: Jogo) {
        val tablet = resources.configuration.smallestScreenWidthDp >= 600
        val arquivos = ArquivosSkin(this)
        temaProprio = arquivos.escolhas(jogo).keys
        skins = buildMap {
            for (deitado in listOf(false, true)) {
                val (id, skin) = arquivos.daVez(jogo, deitado) ?: continue
                skin.versao(deitado, tablet)?.let { put(deitado, id to it) }
            }
        }
    }

    fun escolherTelas(deitado: Boolean, novas: Telas) {
        layouts[deitado] = novas
        val dados = Properties()
        layouts.forEach { (chave, telas) -> dados.setProperty(chaveDoLayout(chave), telas.name) }
        operar("Não consegui lembrar a disposição das telas.") { dados.gravarEm(it.layouts) }
    }

    private fun lerLayouts(jogo: Jogo) {
        if (!jogo.layouts.exists()) return
        val dados = Properties().apply { jogo.layouts.inputStream().use { load(it) } }
        for (deitado in listOf(false, true)) {
            Telas.entries.find { it.name == dados.getProperty(chaveDoLayout(deitado)) }?.let { layouts[deitado] = it }
        }
    }

    private fun chaveDoLayout(deitado: Boolean) = if (deitado) "deitado" else "em_pe"

    /** Único lugar que diz ao core onde e como desenhar. [area] e [tela] em dp. Com [skin], cada tela do DS vai para o lugar dela. */
    fun definirTela(area: Rect, tela: Size, telas: Telas, skin: VersaoSkin?) {
        soltarTudo()
        sessao.screens = skin?.telas.orEmpty().map { parte ->
            val destino = parte.destino.em(area)
            ScreenRegion(
                // Meio pixel para dentro: na borda, o filtro misturaria uma linha da outra tela
                RectF(parte.origem.left + 0.5f / 256, parte.origem.top + 0.5f / 384, parte.origem.right - 0.5f / 256, parte.origem.bottom - 0.5f / 384),
                RectF(destino.left / tela.width, destino.top / tela.height, destino.right / tela.width, destino.bottom / tela.height),
            )
        }
        sessao.viewport = RectF(area.left / tela.width, area.top / tela.height, area.right / tela.width, area.bottom / tela.height)
        if (!viva || telas == telasNoCore) return
        telasNoCore = telas
        operar("Não consegui trocar as telas.") { sessao.updateVariables(Variable(VARIAVEL_TELAS, telas.valor)) }
    }

    // Entrada

    /** Teclas sob os dedos, já somadas. */
    fun tocarTeclas(teclas: Set<Int>) {
        if (vibrar && (teclas - teclasDoToque).isNotEmpty()) {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        teclasDoToque = teclas
        enviarTeclas()
    }

    /** Único lugar que leva um dedo para a tela de toque do DS. [ponto], [area] e [tela] em dp. */
    fun tocarTela(ponto: Offset, area: Rect, tela: Size) {
        // Quem arrasta para fora continua tocando na borda, como a caneta no aparelho
        val x = ponto.x.coerceIn(area.left + 0.5f, area.right - 0.5f)
        val y = ponto.y.coerceIn(area.top + 0.5f, area.bottom - 0.5f)
        sessao.sendTouchEvent(2 * x / tela.width - 1, 2 * y / tela.height - 1)
    }

    fun soltarTela() = sessao.sendTouchEvent(-10f, -10f)

    fun tocouNaTela() {
        usandoControle = false
    }

    private fun soltarTudo() {
        teclasDoToque = emptySet()
        teclasFisicas = emptySet()
        teclasDosEixos = emptySet()
        enviarTeclas()
        sessao.sendTouchEvent(-10f, -10f)
    }

    private fun enviarTeclas() {
        val agora = teclasDoToque + teclasFisicas + teclasDosEixos
        (agora - apertadas).forEach { sessao.sendKeyEvent(KeyEvent.ACTION_DOWN, it) }
        (apertadas - agora).forEach { sessao.sendKeyEvent(KeyEvent.ACTION_UP, it) }
        apertadas = agora
    }

    // O método é público no Android; a anotação que o lint acusa é só da classe intermediária
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) if (pausado) continuar() else pausar()
            return true
        }
        val tecla = TECLAS_FISICAS[event.keyCode]
        // Na pausa o sistema usa o controle para navegar
        if (pausado || tecla == null) return super.dispatchKeyEvent(event)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> teclasFisicas += tecla
            KeyEvent.ACTION_UP -> teclasFisicas -= tecla
        }
        usandoControle = true
        enviarTeclas()
        return true
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val direcional = event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.actionMasked == MotionEvent.ACTION_MOVE
        if (pausado || !direcional) return super.dispatchGenericMotionEvent(event)
        fun eixo(hat: Int, analogico: Int) = listOf(event.getAxisValue(hat), event.getAxisValue(analogico)).maxBy { abs(it) }
        val x = eixo(MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_X)
        val y = eixo(MotionEvent.AXIS_HAT_Y, MotionEvent.AXIS_Y)
        teclasDosEixos = buildSet {
            if (x > 0.5f) add(KeyEvent.KEYCODE_DPAD_RIGHT)
            if (x < -0.5f) add(KeyEvent.KEYCODE_DPAD_LEFT)
            if (y > 0.5f) add(KeyEvent.KEYCODE_DPAD_DOWN)
            if (y < -0.5f) add(KeyEvent.KEYCODE_DPAD_UP)
        }
        if (teclasDosEixos.isNotEmpty()) usandoControle = true
        enviarTeclas()
        return true
    }

    companion object {
        private const val TAG = "Natalic"
        private const val VARIAVEL_TELAS = "melonds_screen_layout1"
        private const val INTERVALO_DA_SRAM = 2000L
        private const val LIMITE_DA_OPERACAO = 8000L
        private const val VELOCIDADE_RAPIDA = 2
        private const val LADO_DA_CAPTURA = 1024
        private const val SEM_ESPACO = "Não consegui salvar. Veja se há espaço livre no celular."

        /** Tela que está com a sessão do core neste processo. */
        @SuppressLint("StaticFieldLeak") // solta em encerrar(), que onDestroy sempre chama
        private var dona: JogoActivity? = null

        /** Pela posição: em controles comuns o A fica embaixo, onde o DS tem o B. */
        private val TECLAS_FISICAS = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_B to KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_X to KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_Y to KeyEvent.KEYCODE_BUTTON_X,
        ) + listOf(
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        ).associateWith { it }

        private fun comecaCom(dados: ByteArray, inicio: ByteArray) =
            dados.size >= inicio.size && inicio.indices.all { dados[it] == inicio[it] }

        fun abrir(context: Context, jogo: Jogo): Intent =
            Intent(context, JogoActivity::class.java).putExtra("jogo", jogo.id)
    }
}
