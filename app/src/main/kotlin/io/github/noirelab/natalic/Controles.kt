package io.github.noirelab.natalic

import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.atan2
import kotlin.math.hypot

/** Disposições de tela do core. [destaque] é a parte da captura que vira miniatura: esquerda, topo, direita, base. */
enum class Telas(val valor: String, val rotulo: String, val destaque: Rect) {
    EM_PE("top-bottom", "Em pé", Rect(0f, 0f, 1f, 0.5f)),
    LADO_A_LADO("left-right", "Lado a lado", Rect(0f, 0f, 0.5f, 1f)),

    /** O largescreen-bottom centraliza a tela menor e ocupa o vão dos botões; o híbrido a põe no alto. */
    FOCO("hybrid-bottom", "Foco", Rect(0f, 0f, 2 / 3f, 1f)),
    SO_TOQUE("bottom", "Só toque", Rect(0f, 0f, 1f, 1f)),
}

class Botao(val tecla: Int, val rotulo: String, val area: Rect)

/** Posição de tudo na tela de jogo, em dp. */
class Disposicao(val jogo: Rect, val direcional: Rect, val botoes: List<Botao>, val acoes: List<BotaoAcao>)

class BotaoAcao(val acao: AcaoSkin, val area: Rect) {
    val comNome get() = area.width > area.height
}

private fun caixa(x: Float, y: Float, largura: Float, altura: Float) = Rect(Offset(x, y), Size(largura, altura))

/** Com o celular em pé cabe o nome embaixo de cada ação. */
private const val LARGURA_ACAO = 64f
private const val ALTURA_ACAO = 56f
private const val LADO_ACAO_COMPACTA = 48f

/**
 * Salvar e abrir no canto esquerdo do alto da tela, acelerar e menu no direito. O meio fica livre para a câmera.
 * Só entram as ações em [quais], para não repetir as que uma skin já desenha.
 */
fun barraDeAcoes(
    largura: Float, compacta: Boolean, quais: Set<AcaoSkin> = ACOES, esquerda: Float = 8f, direita: Float = 8f,
): List<BotaoAcao> {
    val w = if (compacta) LADO_ACAO_COMPACTA else LARGURA_ACAO
    val h = if (compacta) LADO_ACAO_COMPACTA else ALTURA_ACAO
    val nosCantos = listOf(
        AcaoSkin.SALVAR to esquerda, AcaoSkin.CARREGAR to esquerda + w,
        AcaoSkin.ALTERNAR_VELOCIDADE to largura - direita - 2 * w, AcaoSkin.MENU to largura - direita - w,
    )
    return nosCantos.filter { it.first in quais }.map { (acao, x) -> BotaoAcao(acao, caixa(x, 0f, w, h)) }
}

/** Ações que todo tema oferece durante o jogo. */
val ACOES = setOf(AcaoSkin.SALVAR, AcaoSkin.CARREGAR, AcaoSkin.MENU, AcaoSkin.ALTERNAR_VELOCIDADE)

/** [margem] são os recortes da tela (câmera e cantos), em dp. */
fun disposicao(largura: Float, altura: Float, margem: Rect, telas: Telas): Disposicao =
    if (altura > largura) emPe(largura, altura, margem) else deitado(largura, altura, margem, telas)

private fun losango(x: Float, y: Float, lado: Float) = listOf(
    Botao(KeyEvent.KEYCODE_BUTTON_X, "X", caixa(x + lado, y, lado, lado)),
    Botao(KeyEvent.KEYCODE_BUTTON_Y, "Y", caixa(x, y + lado, lado, lado)),
    Botao(KeyEvent.KEYCODE_BUTTON_A, "A", caixa(x + 2 * lado, y + lado, lado, lado)),
    Botao(KeyEvent.KEYCODE_BUTTON_B, "B", caixa(x + lado, y + 2 * lado, lado, lado)),
)

private fun emPe(w: Float, h: Float, margem: Rect): Disposicao {
    val topo = h - margem.bottom - 262f
    val meio = w / 2
    return Disposicao(
        jogo = Rect(0f, margem.top.coerceAtLeast(ALTURA_ACAO), w, topo),
        direcional = caixa(16f, topo + 64, 144f, 144f),
        botoes = losango(w - 160, topo + 64, 48f) + listOf(
            Botao(KeyEvent.KEYCODE_BUTTON_L1, "L", caixa(16f, topo + 10, 96f, 44f)),
            Botao(KeyEvent.KEYCODE_BUTTON_R1, "R", caixa(w - 112, topo + 10, 96f, 44f)),
            Botao(KeyEvent.KEYCODE_BUTTON_SELECT, "Select", caixa(meio - 94, topo + 212, 88f, 40f)),
            Botao(KeyEvent.KEYCODE_BUTTON_START, "Start", caixa(meio + 6, topo + 212, 88f, 40f)),
        ),
        acoes = barraDeAcoes(w, compacta = false),
    )
}

private fun deitado(w: Float, h: Float, margem: Rect, telas: Telas): Disposicao {
    val lado = 46f
    val esquerda = margem.left + 10
    val direita = w - margem.right - 10 - 3 * lado
    val jogo = Rect(esquerda + 3 * lado + 8, 0f, direita - 8, h)
    // Em cima do L e do R ficam as ações
    val alto = (h / 2 - 1.5f * lado - 87).coerceAtLeast(LADO_ACAO_COMPACTA + 6)
    val centro = (h / 2 - 1.5f * lado).coerceAtLeast(alto + 52)

    // No layout Foco sobra um vão embaixo da tela menor, e os botões do meio cabem nele
    val alturaFoco = jogo.width * 0.5f
    val vao = jogo.width / 3
    val cabeNoVao = telas == Telas.FOCO && alturaFoco <= h && vao >= 180 && alturaFoco / 2 >= 124
    val xVao = jogo.right - vao
    val yVao = h / 2
    val meio = if (cabeNoVao) {
        listOf(
            Botao(KeyEvent.KEYCODE_BUTTON_SELECT, "Select", caixa(xVao + vao / 2 - 90, yVao + 40, 86f, 44f)),
            Botao(KeyEvent.KEYCODE_BUTTON_START, "Start", caixa(xVao + vao / 2 + 4, yVao + 40, 86f, 44f)),
        )
    } else {
        val y = (centro + 3 * lado + 16).coerceAtMost(h - 52)
        listOf(
            Botao(KeyEvent.KEYCODE_BUTTON_SELECT, "Select", caixa(esquerda + 25, y, 88f, 40f)),
            Botao(KeyEvent.KEYCODE_BUTTON_START, "Start", caixa(direita + 25, y, 88f, 40f)),
        )
    }
    return Disposicao(
        jogo = jogo,
        direcional = caixa(esquerda, centro, 3 * lado, 3 * lado),
        botoes = losango(direita, centro, lado) + meio + listOf(
            Botao(KeyEvent.KEYCODE_BUTTON_L1, "L", caixa(esquerda + 10, alto, 118f, 44f)),
            Botao(KeyEvent.KEYCODE_BUTTON_R1, "R", caixa(direita + 3 * lado - 128, alto, 118f, 44f)),
        ),
        acoes = barraDeAcoes(w, compacta = true, esquerda = esquerda, direita = margem.right + 10),
    )
}

/** Teclas do direcional para um toque em [ponto]. Vazio no centro; diagonais acionam duas. */
fun direcoes(area: Rect, ponto: Offset): Set<Int> {
    val d = ponto - area.center
    if (hypot(d.x, d.y) < area.width * 0.12f) return emptySet()
    val setor = Math.floorMod(Math.round(atan2(d.y, d.x) / (Math.PI / 4)).toInt(), 8)
    return buildSet {
        if (setor in listOf(7, 0, 1)) add(KeyEvent.KEYCODE_DPAD_RIGHT)
        if (setor in 1..3) add(KeyEvent.KEYCODE_DPAD_DOWN)
        if (setor in 3..5) add(KeyEvent.KEYCODE_DPAD_LEFT)
        if (setor in 5..7) add(KeyEvent.KEYCODE_DPAD_UP)
    }
}

/** Teclas acionadas por um dedo em [ponto], com 6 dp de folga em volta de cada botão. */
fun Disposicao.teclasEm(ponto: Offset): Set<Int> = when {
    // A folga do direcional não pode roubar um toque dado dentro de um botão
    direcional.inflate(10f).contains(ponto) && botoes.none { it.area.contains(ponto) } -> direcoes(direcional, ponto)
    else -> botoes.filter { it.area.inflate(6f).contains(ponto) }
        .minByOrNull { (it.area.center - ponto).getDistance() }
        ?.let { setOf(it.tecla) }.orEmpty()
}
