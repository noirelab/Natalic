package io.github.noirelab.natalic

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Desenha o fundo e os botões da skin. Onde o jogo aparece, a própria skin é transparente. */
@Composable
fun DesenhoSkin(id: String, versao: VersaoSkin, modifier: Modifier = Modifier, apertadas: Set<Int> = emptySet(), acelerado: Boolean = false) =
    BoxWithConstraints(modifier) {
        val context = LocalContext.current
        val largura = constraints.maxWidth
        val altura = constraints.maxHeight
        val imagens by produceState(emptyMap<String, ImageBitmap>(), id, versao, largura, altura) {
            value = withContext(Dispatchers.IO) {
                val arquivos = ArquivosSkin(context)
                // Um tema normal usa perto de duas telas de imagens. O teto evita que um malfeito esgote a memória
                var pixels = 8L * largura * altura
                versao.tamanhosDasImagens(largura, altura).entries.takeWhile { (_, medida) ->
                    pixels -= medida.width.toLong() * medida.height
                    pixels >= 0
                }.mapNotNull { (nome, medida) ->
                    arquivos.imagem(context, id, nome, medida.width, medida.height)?.let { nome to it.asImageBitmap() }
                }.toMap()
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            versao.fundo?.let(imagens::get)?.let { imagem(it, Rect(0f, 0f, 1f, 1f)) }
            for (item in versao.itens) {
                val apertado = when (item.acao) {
                    // Fica aceso enquanto durar, porque sem isso é fácil esquecer ligado
                    AcaoSkin.ACELERAR, AcaoSkin.ALTERNAR_VELOCIDADE -> acelerado
                    else -> item.teclas.isNotEmpty() && apertadas.containsAll(item.teclas)
                }
                val pressionada = item.imagemPressionada?.let(imagens::get)
                val normal = item.imagem?.let(imagens::get)
                if (apertado && pressionada != null) imagem(pressionada, item.area)
                else normal?.let { imagem(it, item.area, if (apertado) 0.55f else 1f) }

                item.alavanca?.let(imagens::get)?.let {
                    val tamanho = item.tamanhoAlavanca
                    val dx = direcao(apertadas, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT) * tamanho.width / 4
                    val dy = direcao(apertadas, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN) * tamanho.height / 4
                    val centro = item.area.center + Offset(dx, dy)
                    imagem(it, Rect(centro - Offset(tamanho.width / 2, tamanho.height / 2), tamanho))
                }
            }
        }
    }

/** Mostra um quadro do DS (as duas telas empilhadas) nas posições da skin. */
@Composable
fun QuadroNaSkin(quadro: ImageBitmap, versao: VersaoSkin, modifier: Modifier = Modifier) = Canvas(modifier) {
    for (tela in versao.telas) {
        drawImage(
            quadro,
            IntOffset((tela.origem.left * quadro.width).roundToInt(), (tela.origem.top * quadro.height).roundToInt()),
            IntSize((tela.origem.width * quadro.width).roundToInt(), (tela.origem.height * quadro.height).roundToInt()),
            IntOffset((tela.destino.left * size.width).roundToInt(), (tela.destino.top * size.height).roundToInt()),
            IntSize((tela.destino.width * size.width).roundToInt(), (tela.destino.height * size.height).roundToInt()),
        )
    }
}

private fun direcao(apertadas: Set<Int>, menos: Int, mais: Int) = (if (mais in apertadas) 1 else 0) - (if (menos in apertadas) 1 else 0)

private fun DrawScope.imagem(imagem: ImageBitmap, area: Rect, opacidade: Float = 1f) = drawImage(
    imagem,
    dstOffset = IntOffset((area.left * size.width).roundToInt(), (area.top * size.height).roundToInt()),
    dstSize = IntSize((area.width * size.width).roundToInt(), (area.height * size.height).roundToInt()),
    alpha = opacidade,
)

/** Cada imagem é desenhada uma vez, no maior tamanho em que aparece. */
private fun VersaoSkin.tamanhosDasImagens(largura: Int, altura: Int): Map<String, IntSize> = buildMap {
    fun pedir(nome: String?, tamanho: Size) {
        if (nome == null) return
        val antes = get(nome) ?: IntSize.Zero
        // Uma área absurda no arquivo não pode virar uma imagem maior que a tela
        put(
            nome,
            IntSize(
                maxOf(antes.width, (tamanho.width * largura).roundToInt().coerceIn(1, largura.coerceAtLeast(1))),
                maxOf(antes.height, (tamanho.height * altura).roundToInt().coerceIn(1, altura.coerceAtLeast(1))),
            ),
        )
    }
    pedir(fundo, Size(1f, 1f))
    for (item in itens) {
        pedir(item.imagem, item.area.size)
        pedir(item.imagemPressionada, item.area.size)
        pedir(item.alavanca, item.tamanhoAlavanca)
    }
}

/** Escolha da skin padrão, ou da skin de um [jogo]. */
@Composable
fun TelaSkins(estado: EstadoLauncher, jogo: Jogo?, margem: PaddingValues, aoFechar: () -> Unit) {
    var deitado by rememberSaveable { mutableStateOf(false) }
    var excluir by rememberSaveable { mutableStateOf<String?>(null) }
    val seletor = rememberLauncherForActivityResult(OpenDocument()) { uri -> if (uri != null) estado.importarSkin(uri) }
    BackHandler(onBack = aoFechar)

    val fundo = rememberFundo()
    val padrao = estado.skinPadrao[deitado]
    val escolhida = if (jogo == null) padrao ?: SKIN_NATALIC else estado.skinsDoJogo[deitado]
    val skins = estado.skins.mapNotNull { (id, skin) -> skin.versao(deitado, tablet = false)?.let { Triple(id, skin.nome, it) } }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(if (deitado) 280.dp else 108.dp),
            Modifier.fillMaxSize().fonteDoVidro(fundo).background(Cor.fundo),
            contentPadding = PaddingValues(
                margem.calculateLeftPadding(LayoutDirection.Ltr), margem.calculateTopPadding(),
                margem.calculateRightPadding(LayoutDirection.Ltr), margem.calculateBottomPadding() + 88.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Box(
                        Modifier.size(48.dp).toque(CircleShape, aoTocar = aoFechar).background(Cor.superficie),
                        Alignment.Center,
                    ) { Icone(R.drawable.ic_arrow_left, "Voltar", tamanho = 24.dp) }
                    Texto(if (jogo == null) "Temas" else "Tema do jogo", Tipo.display, Modifier.padding(top = 12.dp).semantics { heading() })
                    Texto(jogo?.titulo ?: "Vale para todos os jogos", Tipo.apoio, cor = Cor.secundario, linhas = 2)
                    Row(Modifier.padding(top = 20.dp).fillMaxWidth().background(Cor.superficie, CircleShape).padding(4.dp)) {
                        for ((nome, valor) in listOf("Em pé" to false, "Deitado" to true)) {
                            val ativa = valor == deitado
                            Box(
                                Modifier.weight(1f).toque(CircleShape, Role.Tab) { deitado = valor }.semantics { selected = ativa }
                                    .background(if (ativa) Cor.texto else Color.Transparent).heightIn(min = 48.dp),
                                Alignment.Center,
                            ) { Texto(nome, Tipo.apoioForte, cor = if (ativa) Cor.sobreClaro else Cor.texto) }
                        }
                    }
                }
            }
            if (jogo != null) item(key = "padrao") {
                val nome = skins.find { it.first == padrao }?.second ?: "Natalic"
                Cartao(nome, escolhida == null, deitado, { estado.escolherSkin(jogo, deitado, null) }) {
                    Box(Modifier.fillMaxSize().background(Cor.superficie), Alignment.Center) {
                        Texto("Usar a padrão", Tipo.apoioForte, Modifier.padding(8.dp), linhas = 3, alinhamento = TextAlign.Center)
                    }
                }
            }
            item(key = SKIN_NATALIC) {
                Cartao("Natalic", escolhida == SKIN_NATALIC, deitado, { estado.escolherSkin(jogo, deitado, SKIN_NATALIC) }) {
                    PreviaNatalic(deitado)
                }
            }
            items(skins, key = { it.first }) { (id, nome, versao) ->
                Cartao(
                    nome, escolhida == id, deitado, { estado.escolherSkin(jogo, deitado, id) },
                    aoSegurar = if (id in SKINS_EMBUTIDAS) null else ({ excluir = id }),
                ) {
                    PreviaSkin(id, versao)
                }
            }
        }
        BotaoVidro(
            fundo, R.drawable.ic_plus, "Importar tema", Modifier.align(Alignment.BottomEnd).padding(margem), 64.dp,
        ) { estado.escolher { seletor.launch(arrayOf("*/*")) } }
    }

    estado.skins.find { it.first == excluir }?.let { (id, skin) ->
        Janela({ excluir = null }) {
            Dialogo("Excluir ${skin.nome}?", "Os jogos que usam este tema voltam ao visual do Natalic.", { excluir = null }) {
                BotaoSecundario("Cancelar", Modifier.weight(1f).focoInicial()) { excluir = null }
                BotaoSecundario("Excluir", Modifier.weight(1f)) {
                    excluir = null
                    estado.excluirSkin(id)
                }
            }
        }
    }
}

@Composable
internal fun PreviaSkin(id: String, versao: VersaoSkin) = Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
    val area = Modifier.aspectRatio(versao.tamanho.width / versao.tamanho.height)
    QuadroNaSkin(ImageBitmap.imageResource(R.drawable.previa_jogo), versao, area)
    DesenhoSkin(id, versao, area)
}

/** Os controles de verdade, desenhados como em um celular de 412 x 915 dp e reduzidos até caber. */
@Composable
internal fun PreviaNatalic(deitado: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}.background(Color(0xFF1A0A06))) {
    val tela = if (deitado) Size(915f, 412f) else Size(412f, 915f)
    val telas = if (deitado) Telas.FOCO else Telas.EM_PE
    val disposicao = disposicao(tela.width, tela.height, Rect.Zero, telas)
    val inteira = Rect(0f, 0f, 1f, 1f)
    fun relativa(area: Rect) = Rect(area.left / tela.width, area.top / tela.height, area.right / tela.width, area.bottom / tela.height)
    val toque = telaDeToque(disposicao.jogo, telas)
    val outra = if (deitado) Rect(toque.right, toque.top, toque.right + toque.width / 2, toque.center.y) else toque.translate(0f, -toque.height)
    val versao = VersaoSkin(
        tela, null, emptyList(),
        listOf(TelaSkin(inteira.copy(bottom = 0.5f), relativa(outra)), TelaSkin(inteira.copy(top = 0.5f), relativa(toque))),
    )
    QuadroNaSkin(ImageBitmap.imageResource(R.drawable.previa_jogo), versao, Modifier.fillMaxSize())
    CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / tela.width, 1f)) {
        Box(Modifier.requiredSize(tela.width.dp, tela.height.dp)) {
            Controles(disposicao, emptySet())
            BarraDeAcoes(disposicao.acoes, acelerado = false, aoTocar = null)
        }
    }
}

@Composable
internal fun Cartao(
    nome: String,
    escolhido: Boolean,
    deitado: Boolean,
    aoTocar: () -> Unit,
    aoSegurar: (() -> Unit)? = null,
    previa: @Composable () -> Unit,
) = Column(Modifier.toque(RoundedCornerShape(20.dp, 20.dp, 8.dp, 8.dp), Role.RadioButton, aoSegurar = aoSegurar, aoTocar = aoTocar).semantics { selected = escolhido }) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(if (deitado) 915 / 412f else 412 / 915f)
            .border(if (escolhido) 3.dp else 1.dp, if (escolhido) Cor.destaque else Cor.borda, RoundedCornerShape(20.dp)).padding(if (escolhido) 5.dp else 1.dp)
            .clip(RoundedCornerShape(16.dp)),
    ) {
        previa()
        if (escolhido) {
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp).background(Cor.destaque, CircleShape), Alignment.Center) {
                Icone(R.drawable.ic_check, null, cor = Cor.sobreClaro, tamanho = 16.dp)
            }
        }
    }
    Texto(nome, if (escolhido) Tipo.apoioForte else Tipo.apoio, Modifier.padding(start = 6.dp, top = 8.dp, end = 6.dp, bottom = 4.dp), if (escolhido) Cor.texto else Cor.sobreArte, 2)
}
