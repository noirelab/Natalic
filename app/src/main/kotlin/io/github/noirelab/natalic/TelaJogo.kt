package io.github.noirelab.natalic

import android.icu.text.SimpleDateFormat
import android.text.format.DateUtils
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private val Relevo = Color.White.copy(alpha = 0.10f)
private val RelevoApertado = Color.White.copy(alpha = 0.28f)
/** Escuro o bastante para o ícone branco aparecer sobre uma skin clara. */
private val FundoDaAcao = Color(0xA6101318)
private val Contorno = Color.White.copy(alpha = 0.18f)
private val Rotulo = Color(0xFFC3CBD6)

@Composable
fun TelaJogo(tela: JogoActivity) {
    val erro = tela.erro
    if (erro != null) {
        BackHandler { tela.sair(semSalvar = true) }
        return TelaErro(erro) { tela.sair(semSalvar = true) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tamanho = Size(maxWidth.value, maxHeight.value)
        val deitado = tamanho.width >= tamanho.height
        val telas = tela.telas(deitado)
        val recortes = WindowInsets.displayCutout
        val margem = with(LocalDensity.current) {
            val direcao = LocalLayoutDirection.current
            Rect(
                recortes.getLeft(this, direcao).toDp().value, recortes.getTop(this).toDp().value,
                recortes.getRight(this, direcao).toDp().value, recortes.getBottom(this).toDp().value,
            )
        }
        val disposicao = remember(tamanho, margem, telas) { disposicao(tamanho.width, tamanho.height, margem, telas) }
        val skin = if (tela.pronta) tela.skin(deitado) else null
        val acoes = remember(skin, disposicao) {
            if (skin == null) disposicao.acoes else barraDeAcoes(tamanho.width, skin.second.acoesQueFaltam)
        }
        val encaixe = remember(skin, tamanho, acoes) { skin?.second?.encaixar(tamanho, acoes) }
        LaunchedEffect(disposicao, encaixe, tela.pronta) { tela.definirTela(encaixe ?: disposicao.jogo, tamanho, telas, skin?.second) }

        // A superfície fica fora da fonte do vidro, porque o Compose não enxerga o que ela desenha
        if (tela.pronta) AndroidView({ tela.superficie }, Modifier.fillMaxSize())
        val fundo = rememberFundo()
        Box(Modifier.fillMaxSize().fonteDoVidro(fundo)) {
            tela.captura?.let {
                // Depois de girar, a superfície parada ainda tem o quadro na posição antiga
                val girou = remember(it) { tamanho } != tamanho
                if (girou) Box(Modifier.fillMaxSize().background(Cor.fundo))
                if (skin == null || encaixe == null) Image(it, null, Modifier.area(disposicao.jogo), contentScale = ContentScale.Fit)
                // Um quadro capturado em outra disposição, antes de girar, não tem as telas onde a skin espera
                else if (it.height > it.width) QuadroNaSkin(it, skin.second, Modifier.area(encaixe))
            }
            if (skin != null && encaixe != null) DesenhoSkin(skin.first, skin.second, Modifier.area(encaixe), tela.apertadas, tela.velocidade > 1)
            else if (tela.pronta && !tela.usandoControle) Controles(disposicao, tela.apertadas)
        }

        when {
            !tela.pronta -> {
                BackHandler { tela.sair() }
                Box(Modifier.fillMaxSize().background(Cor.fundo), Alignment.Center) {
                    Texto("Abrindo ${tela.jogo?.titulo.orEmpty()}", Tipo.corpo, Modifier.padding(24.dp), Cor.secundario, 2, TextAlign.Center)
                }
            }
            tela.pausado -> {
                BackHandler { if (tela.pergunta != null) tela.pergunta = null else tela.continuar() }
                Box(Modifier.fillMaxSize().background(Color(0x66050609)))
                Box(
                    Modifier.fillMaxSize().padding(
                        start = margem.left.dp + 12.dp, end = margem.right.dp + 12.dp,
                        top = margem.top.dp + 12.dp, bottom = margem.bottom.dp + if (deitado) 12.dp else 24.dp,
                    ),
                    if (deitado) Alignment.Center else Alignment.BottomCenter,
                ) { Pausa(tela, fundo, deitado, telas) }
                tela.pergunta?.let { Perguntas(tela, it) }
            }
            else -> {
                BackHandler { tela.pausar() }
                val dedos = if (skin == null || encaixe == null) {
                    Modifier.dedos(tela, disposicao, telaDeToque(disposicao.jogo, telas), tamanho, { null }, disposicao::teclasEm)
                } else {
                    val versao = skin.second
                    Modifier.dedos(
                        tela, encaixe, versao.telaDeToque(encaixe), tamanho, { versao.itemEm(encaixe, it)?.acao }, { versao.teclasEm(encaixe, it) },
                    )
                }
                Box(Modifier.fillMaxSize().then(dedos)) {
                    if (skin != null || !tela.usandoControle) BarraDeAcoes(acoes, tela.velocidade > 1) { tela.acionar(it, true) }
                }
                LaunchedEffect(tela.aviso) {
                    if (tela.aviso == MOMENTO_SALVO) {
                        delay(2500)
                        tela.aviso = null
                    }
                }
                tela.aviso?.let {
                    Box(Modifier.fillMaxWidth().padding(top = maxOf(margem.top, 48f).dp + 8.dp, start = 12.dp, end = 12.dp), Alignment.TopCenter) {
                        Aviso(it) { tela.aviso = null }
                    }
                }
            }
        }
    }
}

private fun Modifier.area(area: Rect) = offset(area.left.dp, area.top.dp).size(area.width.dp, area.height.dp)

/** Parte de [jogo] coberta pela tela de toque: o core centraliza a imagem sem distorcer. */
fun telaDeToque(jogo: Rect, telas: Telas): Rect {
    val (proporcao, toque) = when (telas) {
        Telas.EM_PE -> 256 / 384f to Rect(0f, 0.5f, 1f, 1f)
        Telas.LADO_A_LADO -> 512 / 192f to Rect(0.5f, 0f, 1f, 1f)
        Telas.FOCO -> 768 / 384f to Rect(0f, 0f, 2 / 3f, 1f)
        Telas.SO_TOQUE -> 256 / 192f to Rect(0f, 0f, 1f, 1f)
    }
    val largura = minOf(jogo.width, jogo.height * proporcao)
    val altura = largura / proporcao
    val x = jogo.center.x - largura / 2
    val y = jogo.center.y - altura / 2
    return Rect(x + toque.left * largura, y + toque.top * altura, x + toque.right * largura, y + toque.bottom * altura)
}

/** Leva cada dedo para os botões ou para a tela de toque. Quem começa em um não vira o outro no meio do caminho. */
private fun Modifier.dedos(
    tela: JogoActivity,
    chave: Any,
    areaDeToque: Rect?,
    tamanho: Size,
    acaoEm: (Offset) -> AcaoSkin?,
    teclasEm: (Offset) -> Set<Int>,
) =
    pointerInput(chave, areaDeToque) {
        val nosBotoes = mutableMapOf<PointerId, Set<Int>>()
        val acoes = mutableMapOf<PointerId, AcaoSkin>()
        var caneta: PointerId? = null
        try {
            awaitPointerEventScope {
                while (true) {
                    for (dedo in awaitPointerEvent().changes) {
                        val ponto = Offset(dedo.position.x.toDp().value, dedo.position.y.toDp().value)
                        when {
                            dedo.changedToDown() -> {
                                val acao = acaoEm(ponto)
                                val teclas = if (tela.usandoControle) emptySet() else teclasEm(ponto)
                                when {
                                    acao != null -> {
                                        acoes[dedo.id] = acao
                                        tela.acionar(acao, true)
                                    }
                                    teclas.isEmpty() && caneta == null && areaDeToque?.contains(ponto) == true -> {
                                        caneta = dedo.id
                                        tela.tocarTela(ponto, areaDeToque, tamanho)
                                    }
                                    // O toque que só traz os botões de volta não aperta nada
                                    !tela.usandoControle -> nosBotoes[dedo.id] = teclas
                                }
                                tela.tocouNaTela()
                            }
                            !dedo.pressed -> {
                                nosBotoes -= dedo.id
                                acoes.remove(dedo.id)?.let { tela.acionar(it, false) }
                                if (dedo.id == caneta) {
                                    caneta = null
                                    tela.soltarTela()
                                }
                            }
                            dedo.id == caneta && areaDeToque != null -> tela.tocarTela(ponto, areaDeToque, tamanho)
                            dedo.id in nosBotoes -> nosBotoes[dedo.id] = teclasEm(ponto)
                        }
                    }
                    tela.tocarTeclas(nosBotoes.values.flatten().toSet())
                }
            }
        } finally {
            tela.tocarTeclas(emptySet())
            tela.soltarTela()
            acoes.values.forEach { tela.acionar(it, false) }
        }
    }

/** Ações fora do DS. [aoTocar] nulo serve às prévias. */
@Composable
internal fun BarraDeAcoes(botoes: List<BotaoAcao>, acelerado: Boolean, aoTocar: ((AcaoSkin) -> Unit)?) {
    for (botao in botoes) {
        val (icone, rotulo) = when (botao.acao) {
            AcaoSkin.SALVAR -> R.drawable.ic_save to "Salvar momento"
            AcaoSkin.CARREGAR -> R.drawable.ic_folder_up to "Abrir último momento"
            AcaoSkin.MENU -> R.drawable.ic_pause to "Pausar"
            else -> R.drawable.ic_fast_forward to if (acelerado) "Voltar à velocidade normal" else "Acelerar"
        }
        val aceso = acelerado && botao.acao == AcaoSkin.ALTERNAR_VELOCIDADE
        val toque = if (aoTocar == null) Modifier else Modifier.toque(CircleShape) { aoTocar(botao.acao) }
        Box(
            Modifier.area(botao.area).then(toque).padding(4.dp)
                .background(if (aceso) Cor.texto else FundoDaAcao, CircleShape).border(1.dp, Contorno, CircleShape),
            Alignment.Center,
        ) { Icone(icone, rotulo, cor = if (aceso) Cor.sobreClaro else Cor.texto, tamanho = 20.dp) }
    }
}

/** Só desenha. Os toques ficam em [dedos]. */
@Composable
internal fun Controles(disposicao: Disposicao, apertadas: Set<Int>) {
    Direcional(disposicao.direcional, apertadas)
    for (botao in disposicao.botoes) {
        val redondo = botao.area.width == botao.area.height
        val forma = CircleShape
        Box(
            Modifier.area(botao.area).background(if (botao.tecla in apertadas) RelevoApertado else Relevo, forma).border(1.dp, Contorno, forma),
            Alignment.Center,
        ) {
            val estilo = when {
                redondo -> Tipo.secao
                botao.rotulo.length == 1 -> Tipo.rotulo
                else -> Tipo.apoioForte
            }
            Texto(botao.rotulo, estilo)
        }
    }
}

@Composable
private fun Direcional(area: Rect, apertadas: Set<Int>) =
    Canvas(Modifier.area(area).semantics { contentDescription = "Direcional" }) {
        val u = size.width / 3
        val raio = CornerRadius(14.dp.toPx())
        val cruz = Path().apply {
            addRoundRect(RoundRect(Rect(u, 0f, 2 * u, 3 * u), raio))
            val deitada = Path().apply { addRoundRect(RoundRect(Rect(0f, u, 3 * u, 2 * u), raio)) }
            op(this, deitada, PathOperation.Union)
        }
        drawPath(cruz, Relevo)
        val seta = 5.dp.toPx()
        val altura = 4.dp.toPx()
        for ((tecla, dx, dy) in listOf(
            Triple(KeyEvent.KEYCODE_DPAD_UP, 0, -1), Triple(KeyEvent.KEYCODE_DPAD_DOWN, 0, 1),
            Triple(KeyEvent.KEYCODE_DPAD_LEFT, -1, 0), Triple(KeyEvent.KEYCODE_DPAD_RIGHT, 1, 0),
        )) {
            val centro = center + Offset(dx * u, dy * u)
            if (tecla in apertadas) clipPath(cruz) { drawRect(Contorno, centro - Offset(u / 2, u / 2), Size(u, u)) }
            drawPath(
                Path().apply {
                    moveTo(centro.x + dx * altura, centro.y + dy * altura)
                    lineTo(centro.x - dx * altura + dy * seta, centro.y - dy * altura + dx * seta)
                    lineTo(centro.x - dx * altura - dy * seta, centro.y - dy * altura - dx * seta)
                    close()
                },
                Cor.texto,
            )
        }
        drawPath(cruz, Contorno, style = Stroke(1.dp.toPx()))
    }

// Pausa

@Composable
private fun Pausa(tela: JogoActivity, fundo: Fundo, deitado: Boolean, telas: Telas) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(tela.pergunta) { if (tela.pergunta == null) foco.requestFocus() }
    val forma = RoundedCornerShape(32.dp)
    val painel = Modifier.widthIn(max = if (deitado) 800.dp else 440.dp).vidro(fundo, forma, 0.66f)
        .verticalScroll(rememberScrollState()).padding(20.dp)
    val principal = @Composable {
        Cabecalho(tela)
        BotaoPrincipal("Continuar", R.drawable.ic_play, Modifier.padding(top = 18.dp).fillMaxWidth().focusRequester(foco), tela::continuar)
        tela.aviso?.let { Aviso(it, Modifier.padding(top = 12.dp)) { tela.aviso = null } }
    }
    val saidas = @Composable {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(12.dp)) {
            BotaoSecundario("Reiniciar…", Modifier.weight(1f), R.drawable.ic_rotate_ccw) { tela.pergunta = Pergunta.Reiniciar }
            BotaoSecundario("Sair", Modifier.weight(1f), R.drawable.ic_log_out) { tela.sair() }
        }
    }
    if (deitado) {
        Row(painel, Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)) {
                principal()
                Velocidade(tela)
                saidas()
            }
            Column(Modifier.weight(1f)) {
                Momentos(tela, primeiro = true)
                if (tela.skin(deitado) == null) DisposicaoDasTelas(telas) { tela.escolherTelas(deitado, it) }
            }
        }
    } else {
        Column(painel) {
            principal()
            Momentos(tela)
            Velocidade(tela)
            if (tela.skin(deitado) == null) DisposicaoDasTelas(telas) { tela.escolherTelas(deitado, it) }
            saidas()
        }
    }
}

@Composable
private fun Cabecalho(tela: JogoActivity) = Row(verticalAlignment = Alignment.CenterVertically) {
    tela.jogo?.let { Capa(it, Modifier.size(56.dp), 14.dp) }
    Column(Modifier.padding(start = 14.dp)) {
        Texto(tela.jogo?.titulo.orEmpty(), Tipo.secao)
        tela.salvoEm?.let { Texto(if (DateUtils.isToday(it)) "Salvo às ${quando(it)}" else "Salvo em ${quando(it)}", Tipo.apoio, cor = Rotulo) }
    }
}

@Composable
private fun Secao(titulo: String, primeiro: Boolean = false) =
    Texto(titulo, Tipo.apoioForte, Modifier.padding(top = if (primeiro) 0.dp else 16.dp, bottom = 8.dp), Rotulo)

@Composable
private fun Momentos(tela: JogoActivity, primeiro: Boolean = false) {
    Secao("Momentos salvos", primeiro)
    val forma = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.size(108.dp, 81.dp).toque(forma, rotulo = "Salvar um momento", aoTocar = { tela.salvarMomento() }).background(Cor.relevo),
            Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Icone(R.drawable.ic_plus, null, cor = Cor.destaque, tamanho = 24.dp)
            Texto("Salvar", Tipo.apoioForte, cor = Cor.destaque)
        }
        for (momento in tela.momentos) {
            Column {
                Box(
                    Modifier.size(108.dp, 81.dp).toque(forma, rotulo = "Abrir ou excluir") { tela.pergunta = Pergunta.Abrir(momento) }
                        .background(Cor.relevo),
                ) {
                    rememberImagem(momento.tela.takeIf { it.exists() }).let {
                        // Sem imagem, a descrição ainda diz qual é o momento
                        if (it == null) Spacer(Modifier.fillMaxSize().semantics { contentDescription = "Momento de ${quando(momento.quando)}" })
                        else Image(it, "Momento de ${quando(momento.quando)}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Texto(quando(momento.quando), Tipo.legenda, Modifier.padding(top = 5.dp).widthIn(max = 108.dp), Rotulo)
            }
        }
    }
}

@Composable
private fun Velocidade(tela: JogoActivity) {
    Secao("Velocidade")
    val forma = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().height(48.dp).background(Cor.relevo, forma)) {
        for (valor in 1..4) {
            val atual = valor == tela.velocidade
            Box(
                Modifier.weight(1f).height(48.dp).semantics { selected = atual }.toque(forma, Role.RadioButton) { tela.mudarVelocidade(valor) }
                    .padding(4.dp).background(if (atual) Cor.texto else Color.Transparent, forma),
                Alignment.Center,
            ) { Texto("${valor}x", Tipo.apoioForte, cor = if (atual) Cor.sobreClaro else Cor.texto) }
        }
    }
}

/** Retângulos em dp de cada tela. Verdadeiro marca a tela de toque. */
private fun miniatura(telas: Telas): List<Pair<Rect, Boolean>> = when (telas) {
    Telas.EM_PE -> listOf(Rect(27f, 10f, 51f, 28f) to false, Rect(27f, 30f, 51f, 48f) to true)
    Telas.LADO_A_LADO -> listOf(Rect(12f, 20f, 38f, 39f) to false, Rect(40f, 20f, 66f, 39f) to true)
    Telas.FOCO -> listOf(Rect(12f, 14f, 46f, 40f) to true, Rect(48f, 14f, 66f, 27f) to false)
    Telas.SO_TOQUE -> listOf(Rect(20f, 13f, 58f, 41f) to true)
}

@Composable
private fun DisposicaoDasTelas(atual: Telas, aoEscolher: (Telas) -> Unit) {
    Secao("Telas")
    val forma = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        for (telas in Telas.entries) {
            val escolhida = telas == atual
            Column(
                Modifier.weight(1f).heightIn(min = 80.dp).semantics { selected = escolhida }
                    .toque(forma, Role.RadioButton) { aoEscolher(telas) }
                    .background(if (escolhida) Color.White.copy(alpha = 0.16f) else Cor.relevo),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(78.dp, 56.dp)) {
                    for ((area, toque) in miniatura(telas)) drawRoundRect(
                        if (toque) Cor.destaque else Color(0xFF7F8A99),
                        Offset(area.left.dp.toPx(), area.top.dp.toPx()), Size(area.width.dp.toPx(), area.height.dp.toPx()),
                        CornerRadius(3.dp.toPx()),
                    )
                }
                Texto(telas.rotulo, Tipo.legenda, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp), if (escolhida) Cor.texto else Rotulo, 2, TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Aviso(texto: String, modifier: Modifier = Modifier, aoFechar: () -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Row(
        modifier.widthIn(max = 480.dp).fillMaxWidth().background(Cor.superficie, forma).border(1.dp, Cor.borda, forma).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Texto(texto, Tipo.apoio, Modifier.weight(1f).padding(vertical = 12.dp), linhas = 5)
        Box(Modifier.size(48.dp).toque(CircleShape, aoTocar = aoFechar), Alignment.Center) { Icone(R.drawable.ic_x, "Fechar aviso", tamanho = 20.dp) }
    }
}

@Composable
private fun Perguntas(tela: JogoActivity, pergunta: Pergunta) {
    val fechar = { tela.pergunta = null }
    when (pergunta) {
        Pergunta.Reiniciar -> Decisao(
            "Reiniciar o jogo?", "O jogo volta para o começo, com o último save feito dentro dele. Para poder voltar a este ponto, salve um momento antes.",
            "Reiniciar", fechar,
        ) { tela.reiniciar() }
        Pergunta.SairSemSalvar -> Decisao(
            "Sair sem salvar?", "Não consegui gravar o progresso. Libere espaço no celular e tente sair de novo, ou perca o que jogou desde o último save.",
            "Sair assim", fechar,
        ) { tela.sair(semSalvar = true) }
        is Pergunta.Excluir -> Decisao(
            "Excluir este momento?", "O ponto salvo em ${quando(pergunta.momento.quando)} some para sempre.", "Excluir", fechar,
        ) { tela.excluir(pergunta.momento) }
        is Pergunta.Abrir -> Pedido(
            "Abrir o momento de ${quando(pergunta.momento.quando)}?", "O jogo sai do ponto atual. Para poder voltar a ele, salve um momento antes.", fechar,
        ) { foco ->
            BotaoSecundario("Excluir", Modifier.weight(1f)) { tela.pergunta = Pergunta.Excluir(pergunta.momento) }
            BotaoPrincipal("Abrir", null, Modifier.weight(1f).focusRequester(foco)) {
                fechar()
                tela.carregar(pergunta.momento)
            }
        }
    }
}

@Composable
private fun Decisao(titulo: String, texto: String, acao: String, aoFechar: () -> Unit, aoConfirmar: () -> Unit) =
    Pedido(titulo, texto, aoFechar) { foco ->
        BotaoSecundario("Cancelar", Modifier.weight(1f).focusRequester(foco), aoTocar = aoFechar)
        BotaoPrincipal(acao, null, Modifier.weight(1f)) {
            aoFechar()
            aoConfirmar()
        }
    }

@Composable
private fun Pedido(titulo: String, texto: String, aoFechar: () -> Unit, acoes: @Composable RowScope.(FocusRequester) -> Unit) {
    val foco = remember(titulo) { FocusRequester() }
    Dialogo(titulo, texto, aoFechar) { acoes(foco) }
    LaunchedEffect(foco) { foco.requestFocus() }
}

@Composable
private fun TelaErro(texto: String, aoVoltar: () -> Unit) = Column(
    Modifier.fillMaxSize().background(Cor.fundo).verticalScroll(rememberScrollState()).padding(32.dp),
    Arrangement.Center, Alignment.CenterHorizontally,
) {
    Texto("Não deu para jogar", Tipo.titulo, linhas = 2, alinhamento = TextAlign.Center)
    Texto(texto, Tipo.corpo, Modifier.padding(top = 12.dp).widthIn(max = 380.dp), Cor.secundario, 8, TextAlign.Center)
    Spacer(Modifier.height(28.dp))
    BotaoPrincipal("Voltar", R.drawable.ic_arrow_left, aoTocar = aoVoltar)
}

private fun quando(instante: Long): String =
    SimpleDateFormat(if (DateUtils.isToday(instante)) "HH:mm" else "d MMM, HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(instante))
