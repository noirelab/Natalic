package io.github.noirelab.natalic

import android.annotation.SuppressLint
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceView
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.session.LibretroDroidSession
import com.swordfish.libretrodroid.session.SessionConfig
import com.swordfish.libretrodroid.session.SessionState
import java.io.File
import kotlinx.coroutines.launch

/** Prova técnica: abre um jogo de DS com vídeo, áudio, toque e troca de layout. Sem interface final. */
class MainActivity : ComponentActivity() {

    private val sessao = LibretroDroidSession
    private var layoutAtual = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val jogo = localizarJogo()
        if (jogo == null) {
            setContentView(TextView(this).apply { text = "Copie um .nds para ${getExternalFilesDir(null)}" })
            return
        }

        val superficie = criarSuperficie()
        val aviso = TextView(this)
        val botaoLayout = Button(this).apply {
            text = LAYOUTS[layoutAtual]
            setOnClickListener {
                layoutAtual = (layoutAtual + 1) % LAYOUTS.size
                text = LAYOUTS[layoutAtual]
                lifecycleScope.launch {
                    sessao.updateVariables(Variable("melonds_screen_layout1", LAYOUTS[layoutAtual]))
                }
            }
        }
        setContentView(
            FrameLayout(this).apply {
                fitsSystemWindows = true
                addView(superficie)
                addView(aviso)
                addView(botaoLayout, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
            }
        )

        sessao.create(
            SessionConfig(
                coreFilePath = "libmelondsds.so",
                game = SessionConfig.GameSource.Path(jogo.absolutePath),
                systemDirectory = filesDir.absolutePath,
                savesDirectory = filesDir.absolutePath,
                variables = arrayOf(
                    // O core pede OpenGL de desktop e o LibretroDroid só oferece OpenGL ES
                    Variable("melonds_render_mode", "software"),
                    Variable("melonds_touch_mode", "touch"),
                    Variable("melonds_number_of_screen_layouts", "1"),
                    Variable("melonds_screen_layout1", LAYOUTS[layoutAtual]),
                ),
                glesVersion = SessionConfig.GlesVersion.GLES_3,
                refreshRate = ContextCompat.getDisplayOrDefault(this).refreshRate,
            )
        )
        sessao.attach(superficie)

        lifecycleScope.launch {
            sessao.state.collect { estado ->
                Log.i(TAG, "sessão: $estado")
                if (estado is SessionState.Failed) {
                    Log.e(TAG, "falha ao abrir ${jogo.name}", estado.error)
                    aviso.text = "Falha: ${estado.error}"
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        sessao.start()
    }

    override fun onStop() {
        sessao.stop()
        super.onStop()
    }

    override fun onDestroy() {
        sessao.detach()
        sessao.destroy()
        super.onDestroy()
    }

    /** Usa o primeiro .nds copiado para a pasta do app; sem ele, o homebrew embutido no build de debug. */
    private fun localizarJogo(): File? {
        getExternalFilesDir(null)?.listFiles { f -> f.extension.equals("nds", ignoreCase = true) }
            ?.minByOrNull { it.name }
            ?.let { return it }

        if (assets.list("")?.contains(DEMO) != true) return null
        val destino = File(filesDir, DEMO)
        if (!destino.exists()) {
            val temporario = File(filesDir, "$DEMO.tmp")
            assets.open(DEMO).use { origem -> temporario.outputStream().use { origem.copyTo(it) } }
            check(temporario.renameTo(destino)) { "não foi possível gravar $destino" }
        }
        return destino
    }

    // Superfície de jogo: o toque vai para o core, não há clique para acessibilidade
    @SuppressLint("ClickableViewAccessibility")
    private fun criarSuperficie() = SurfaceView(this).apply {
        keepScreenOn = true
        setOnTouchListener { view, evento ->
            when (evento.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> sessao.sendTouchEvent(
                    (2f * evento.x / view.width - 1f).coerceIn(-1f, 1f),
                    (2f * evento.y / view.height - 1f).coerceIn(-1f, 1f),
                )
                // Fora da faixa de -1 a 1 significa dedo solto
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> sessao.sendTouchEvent(-10f, -10f)
            }
            true
        }
    }

    private companion object {
        const val TAG = "Natalic"
        const val DEMO = "motmot.nds"

        // Valores de melonds_screen_layout1 aceitos pelo core
        val LAYOUTS = listOf("top-bottom", "left-right", "hybrid-bottom", "largescreen-bottom", "bottom", "top")
    }
}
