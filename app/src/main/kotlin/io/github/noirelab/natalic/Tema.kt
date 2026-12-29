package io.github.noirelab.natalic

import android.graphics.BitmapFactory
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Cor {
    val fundo = Color(0xFF090B10)
    val superficie = Color(0xFF171B24)
    val texto = Color(0xFFF4F6FA)
    val secundario = Color(0xFFA9B3C1)
    val sobreArte = Color(0xFFDCE3EC)

    /** Só para seleção, foco e as ações de adicionar e salvar. */
    val destaque = Color(0xFF8FD6F5)
    val sobreClaro = Color(0xFF0B0E14)
    val vidro = Color(0xFF12161E)
    val borda = Color.White.copy(alpha = 0.16f)
    val relevo = Color.White.copy(alpha = 0.08f)
}

@OptIn(ExperimentalTextApi::class)
private val Figtree = FontFamily(
    listOf(400, 500, 600, 700).map {
        Font(R.font.figtree, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    }
)

/** Escala única do app: 40, 28, 20, 16, 14 e 12. */
object Tipo {
    private fun estilo(tamanho: Int, linha: Int, peso: Int, entreletra: Float = 0f) = TextStyle(
        fontFamily = Figtree, fontSize = tamanho.sp, lineHeight = linha.sp,
        fontWeight = FontWeight(peso), letterSpacing = entreletra.sp,
    )

    val display = estilo(40, 44, 700, -1f)
    val titulo = estilo(28, 34, 700, -0.5f)
    val secao = estilo(20, 26, 700, -0.2f)
    val corpo = estilo(16, 24, 400)
    val rotulo = estilo(16, 22, 600)
    val apoio = estilo(14, 20, 400)
    val apoioForte = estilo(14, 20, 600)
    val legenda = estilo(12, 16, 600)
}

@Composable
fun Texto(
    texto: String,
    estilo: TextStyle,
    modifier: Modifier = Modifier,
    cor: Color = Cor.texto,
    linhas: Int = 1,
    alinhamento: TextAlign = TextAlign.Start,
) = BasicText(
    texto, modifier, estilo.copy(color = cor, textAlign = alinhamento),
    overflow = TextOverflow.Ellipsis, maxLines = linhas,
)

@Composable
fun Icone(@DrawableRes id: Int, descricao: String?, modifier: Modifier = Modifier, cor: Color = Cor.texto, tamanho: Dp = 22.dp) =
    Image(painterResource(id), descricao, modifier.size(tamanho), colorFilter = ColorFilter.tint(cor))

/** Toque com retorno visual imediato e contorno de foco para quem navega com controle. */
fun Modifier.toque(
    forma: Shape,
    papel: Role = Role.Button,
    rotulo: String? = null,
    aoSegurar: (() -> Unit)? = null,
    aoTocar: () -> Unit,
): Modifier = composed {
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    val focado by interacao.collectIsFocusedAsState()
    alpha(if (pressionado) 0.7f else 1f)
        .then(if (focado) Modifier.border(3.dp, Cor.destaque, forma) else Modifier)
        .clip(forma)
        .combinedClickable(interacao, null, onClickLabel = rotulo, role = papel, onLongClick = aoSegurar, onClick = aoTocar)
}

/** Conteúdo que aparece desfocado atrás de um [vidro]. */
class Fundo(val camada: GraphicsLayer) {
    var origem by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberFundo(): Fundo {
    val camada = rememberGraphicsLayer()
    return remember(camada) { Fundo(camada) }
}

fun Modifier.fonteDoVidro(fundo: Fundo): Modifier = this
    .onGloballyPositioned { fundo.origem = it.positionInRoot() }
    .drawWithContent {
        fundo.camada.record { this@drawWithContent.drawContent() }
        drawLayer(fundo.camada)
    }

/**
 * Painel de vidro. O elemento não pode estar dentro do [fonteDoVidro] do mesmo [fundo].
 * O desfoque nativo só existe no Android 12 ou mais novo; antes disso o painel fica quase sólido.
 */
fun Modifier.vidro(fundo: Fundo, forma: Shape, opacidade: Float = 0.58f): Modifier = composed {
    val desfocada = rememberGraphicsLayer()
    var posicao by remember { mutableStateOf(Offset.Zero) }
    val desfoca = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    onGloballyPositioned { posicao = it.positionInRoot() }
        .clip(forma)
        .drawBehind {
            if (desfoca) {
                val raio = 28.dp.toPx()
                desfocada.renderEffect = BlurEffect(raio, raio, TileMode.Clamp)
                desfocada.record {
                    drawRect(Cor.fundo)
                    translate(fundo.origem.x - posicao.x, fundo.origem.y - posicao.y) { drawLayer(fundo.camada) }
                }
                drawLayer(desfocada)
            }
            drawRect(Cor.vidro.copy(alpha = if (desfoca) opacidade else 0.96f))
        }
        .border(1.dp, Cor.borda, forma)
}

@Composable
fun BotaoPrincipal(texto: String, @DrawableRes icone: Int?, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    val forma = RoundedCornerShape(28.dp)
    Row(
        modifier.height(56.dp).toque(forma, aoTocar = aoTocar).background(Cor.texto).padding(horizontal = 24.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icone != null) Icone(icone, null, cor = Cor.sobreClaro, tamanho = 20.dp)
        Texto(texto, Tipo.rotulo.copy(fontWeight = FontWeight(700)), cor = Cor.sobreClaro)
    }
}

@Composable
fun BotaoSecundario(texto: String, modifier: Modifier = Modifier, @DrawableRes icone: Int? = null, cor: Color = Cor.texto, aoTocar: () -> Unit) {
    val forma = RoundedCornerShape(26.dp)
    Row(
        modifier.height(52.dp).toque(forma, aoTocar = aoTocar).background(Cor.relevo).padding(horizontal = 20.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        if (icone != null) Icone(icone, null, cor = cor, tamanho = 20.dp)
        Texto(texto, Tipo.rotulo, cor = cor)
    }
}

/** Só o desenho: quem chama cuida do toque e do que o leitor de tela diz. */
@Composable
fun Chave(ligada: Boolean) = Box(
    Modifier.size(52.dp, 32.dp).background(if (ligada) Cor.destaque else Color.White.copy(alpha = 0.16f), CircleShape).padding(4.dp),
    if (ligada) Alignment.CenterEnd else Alignment.CenterStart,
) { Box(Modifier.size(24.dp).background(if (ligada) Cor.sobreClaro else Cor.texto, CircleShape)) }

/** Botão redondo de vidro só com ícone. [descricao] é lida pelo leitor de tela. */
@Composable
fun BotaoVidro(fundo: Fundo, @DrawableRes icone: Int, descricao: String, modifier: Modifier = Modifier, tamanho: Dp = 48.dp, aoTocar: () -> Unit) =
    Box(modifier.size(tamanho).toque(CircleShape, aoTocar = aoTocar).vidro(fundo, CircleShape), Alignment.Center) {
        Icone(icone, descricao)
    }

/** Lê a imagem fora da thread principal e recarrega quando o arquivo muda. */
@Composable
fun rememberImagem(arquivo: File?): ImageBitmap? {
    val versao = arquivo?.lastModified() ?: 0
    // A chave impede que a imagem de um jogo apareça por um instante no lugar da de outro
    return key(arquivo?.path) {
        val imagem by produceState<ImageBitmap?>(null, versao) {
            value = arquivo?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
        }
        imagem
    }
}

/** Capa do jogo. Sem capa escolhida, mostra o ícone da ROM sobre as cores dele. */
@Composable
fun Capa(jogo: Jogo, modifier: Modifier = Modifier, raio: Dp = 18.dp) {
    val forma = RoundedCornerShape(raio)
    val capa = rememberImagem(jogo.capa.takeIf { it.exists() })
    val icone = rememberImagem(jogo.icone.takeIf { it.exists() })
    val cores = remember(icone) { coresDoIcone(icone) }
    Box(modifier.clip(forma).background(Brush.linearGradient(cores)).border(1.dp, Color.White.copy(alpha = 0.12f), forma), Alignment.Center) {
        if (capa != null) {
            Image(capa, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else if (icone != null) {
            Image(icone, null, Modifier.fillMaxSize(0.6f), filterQuality = FilterQuality.None)
        }
    }
}

/** Dois tons escuros a partir da cor mais viva do ícone. */
fun coresDoIcone(icone: ImageBitmap?): List<Color> {
    val padrao = listOf(Color(0xFF263145), Color(0xFF10151F))
    if (icone == null) return padrao
    val pixels = IntArray(icone.width * icone.height).also { icone.readPixels(it) }
    val hsv = FloatArray(3)
    val pesos = FloatArray(12)
    for (p in pixels) {
        if (p ushr 24 < 128) continue
        android.graphics.Color.colorToHSV(p, hsv)
        pesos[(hsv[0] / 30).toInt().coerceIn(0, 11)] += hsv[1] * hsv[2]
    }
    val vencedor = pesos.indices.maxBy { pesos[it] }
    if (pesos[vencedor] < 8f) return padrao
    val matiz = vencedor * 30f + 15f
    return listOf(Color.hsv(matiz, 0.6f, 0.55f), Color.hsv(matiz, 0.65f, 0.2f))
}

/** Janela de decisão do próprio app, sobre um véu escuro. Tocar fora chama [aoFechar]. */
@Composable
fun Dialogo(titulo: String, texto: String?, aoFechar: () -> Unit, acoes: @Composable RowScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xB3050609)).pointerInput(aoFechar) { detectTapGestures { aoFechar() } },
        Alignment.Center,
    ) {
        val forma = RoundedCornerShape(28.dp)
        Column(
            Modifier.safeDrawingPadding().padding(24.dp).widthIn(max = 380.dp).fillMaxWidth().clip(forma).background(Color(0xFF171B24))
                .border(1.dp, Cor.borda, forma)
                .pointerInput(Unit) { detectTapGestures {} }
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Texto(titulo, Tipo.secao, linhas = 3)
            if (texto != null) Texto(texto, Tipo.corpo, Modifier.padding(top = 8.dp), Cor.secundario, linhas = 8)
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), Arrangement.spacedBy(12.dp), content = acoes)
        }
    }
}
