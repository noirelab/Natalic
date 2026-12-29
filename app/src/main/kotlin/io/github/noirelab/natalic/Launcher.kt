package io.github.noirelab.natalic

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.DrawableRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAIOR_NOME = 100

private const val INICIO = 0
private const val BIBLIOTECA = 1
private const val AJUSTES = 2

private const val RECENTES = 0
private const val A_A_Z = 1
private const val NUNCA_JOGADOS = 2

private val portugues = Locale.forLanguageTag("pt-BR")

/** Espaço que o dock ocupa acima da margem de baixo. */
private val ALTURA_DOCK = 72.dp

@Composable
fun Launcher(estado: EstadoLauncher, aoJogar: (Jogo) -> Unit) {
    var aba by rememberSaveable { mutableIntStateOf(INICIO) }
    var busca by rememberSaveable { mutableStateOf<String?>(null) }
    var filtro by rememberSaveable { mutableIntStateOf(RECENTES) }
    var selecionado by rememberSaveable { mutableStateOf<String?>(null) }
    var opcoesDe by rememberSaveable { mutableStateOf<String?>(null) }
    var excluirDe by rememberSaveable { mutableStateOf<String?>(null) }
    var renomearDe by rememberSaveable { mutableStateOf<String?>(null) }
    var capaDe by rememberSaveable { mutableStateOf<String?>(null) }
    /** Jogo cuja skin está sendo escolhida, vazio para a padrão, ou nulo fora dessa tela. */
    var skinsDe by rememberSaveable { mutableStateOf<String?>(null) }
    val jogos = estado.jogos

    // O tipo MIME de .nds muda de um aparelho para outro, por isso qualquer arquivo é aceito
    val seletorDeJogo = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            // O jogo novo aparece no começo dos recentes. O primeiro de todos vai direto para o Início
            aba = if (estado.jogos.isNullOrEmpty()) INICIO else BIBLIOTECA
            busca = null
            filtro = RECENTES
            estado.importar(uri)
        }
    }
    val seletorDeCapa = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        val id = capaDe
        if (uri != null && id != null) estado.trocarCapa(id, uri)
        capaDe = null
    }
    val adicionar = { estado.escolher { seletorDeJogo.launch(arrayOf("*/*")) } }
    val buscar = {
        aba = BIBLIOTECA
        busca = ""
    }

    BackHandler(!jogos.isNullOrEmpty() && (busca != null || aba != INICIO)) {
        if (busca != null) busca = null else aba = INICIO
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Cor.fundo)) {
        val deitado = maxWidth > maxHeight
        val barras = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
        val lateral = max(
            if (deitado) 48.dp else 24.dp,
            16.dp + max(barras.calculateLeftPadding(LayoutDirection.Ltr), barras.calculateRightPadding(LayoutDirection.Ltr)),
        )
        val margem = PaddingValues(lateral, barras.calculateTopPadding() + 8.dp, lateral, barras.calculateBottomPadding() + 8.dp)

        when {
            jogos == null -> Unit
            skinsDe != null -> {
                val jogo = jogos.find { it.id == skinsDe }
                LaunchedEffect(jogo?.id) { jogo?.let(estado::abrirSkinsDo) }
                TelaSkins(estado, jogo, margem) { skinsDe = null }
            }
            jogos.isEmpty() -> PrimeiroUso(deitado, maxHeight, margem, adicionar)
            aba == INICIO && deitado -> InicioDeitado(
                jogos, jogos.find { it.id == selecionado } ?: jogos.ultimoJogado(), maxHeight, margem,
                aoSelecionar = { selecionado = it.id }, aoJogar, aoAbrirOpcoes = { opcoesDe = it.id },
                aoBuscar = buscar, aoAjustar = { aba = AJUSTES },
            )
            else -> {
                val fundo = rememberFundo()
                Box(Modifier.fillMaxSize().fonteDoVidro(fundo)) {
                    when (aba) {
                        INICIO -> Inicio(jogos, this@BoxWithConstraints.maxHeight, margem, aoJogar, { opcoesDe = it.id }, buscar)
                        BIBLIOTECA -> TelaBiblioteca(
                            jogos, busca, { busca = it }, filtro, { filtro = it }, margem, aoJogar, { opcoesDe = it.id },
                        )
                        else -> Ajustes(estado, margem) { skinsDe = "" }
                    }
                    // Mantém a barra de status legível quando a lista rola por baixo dela
                    if (aba != INICIO) {
                        Box(
                            Modifier.fillMaxWidth().height(margem.calculateTopPadding())
                                .background(Brush.verticalGradient(listOf(Cor.fundo.copy(alpha = 0.92f), Color.Transparent))),
                        )
                    }
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(margem.calculateBottomPadding() + 140.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Cor.fundo.copy(alpha = 0.92f)))),
                    )
                }
                Dock(fundo, aba, Modifier.align(Alignment.BottomCenter).padding(margem), adicionar) {
                    busca = null
                    aba = it
                }
            }
        }
    }

    val ocupado = estado.ocupado
    val erro = estado.erro
    val opcoes = jogos?.find { it.id == opcoesDe }
    val excluir = jogos?.find { it.id == excluirDe }
    val renomear = jogos?.find { it.id == renomearDe }
    when {
        ocupado != null -> Janela({}) { Dialogo(ocupado, "Isso pode levar alguns instantes.", {}) {} }
        erro != null -> Janela({ estado.erro = null }) {
            Dialogo("Não deu certo", erro, { estado.erro = null }) {
                BotaoPrincipal("Entendi", null, Modifier.weight(1f).focoInicial()) { estado.erro = null }
            }
        }
        excluir != null -> Janela({ excluirDe = null }) {
            Dialogo(
                "Excluir ${excluir.titulo}?",
                "A cópia do jogo, os saves e os momentos salvos serão apagados do Natalic. Não dá para desfazer.",
                { excluirDe = null },
            ) {
                BotaoSecundario("Cancelar", Modifier.weight(1f).focoInicial()) { excluirDe = null }
                BotaoSecundario("Excluir", Modifier.weight(1f)) {
                    excluirDe = null
                    estado.excluir(excluir)
                }
            }
        }
        renomear != null -> Janela({ renomearDe = null }) {
            Renomear(renomear.titulo, { renomearDe = null }) {
                renomearDe = null
                estado.renomear(renomear.id, it)
            }
        }
        opcoes != null -> Janela({ opcoesDe = null }) {
            Dialogo(opcoes.titulo, null, { opcoesDe = null }) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                    BotaoSecundario("Escolher tema", Modifier.fillMaxWidth(), R.drawable.ic_gamepad_2) {
                        skinsDe = opcoes.id
                        opcoesDe = null
                    }
                    BotaoSecundario("Trocar capa", Modifier.fillMaxWidth().focoInicial(), R.drawable.ic_image) {
                        capaDe = opcoes.id
                        opcoesDe = null
                        estado.escolher { seletorDeCapa.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
                    }
                    BotaoSecundario("Renomear", Modifier.fillMaxWidth(), R.drawable.ic_pencil) {
                        renomearDe = opcoes.id
                        opcoesDe = null
                    }
                    BotaoSecundario("Excluir jogo", Modifier.fillMaxWidth(), R.drawable.ic_trash_2) {
                        excluirDe = opcoes.id
                        opcoesDe = null
                    }
                    BotaoSecundario("Cancelar", Modifier.fillMaxWidth()) { opcoesDe = null }
                }
            }
        }
    }
}

@Composable
private fun Renomear(atual: String, aoFechar: () -> Unit, aoSalvar: (String) -> Unit) {
    var nome by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(atual, TextRange(atual.length))) }
    val forma = RoundedCornerShape(16.dp)
    Dialogo("Renomear jogo", null, aoFechar) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(24.dp)) {
            BasicTextField(
                // O nome que veio do arquivo pode já passar do limite: encurtar tem que funcionar
                nome, { if (it.text.length <= maxOf(MAIOR_NOME, nome.text.length)) nome = it },
                Modifier.fillMaxWidth().focoInicial().semantics { contentDescription = "Nome do jogo" },
                textStyle = Tipo.corpo.copy(color = Cor.texto),
                singleLine = true,
                cursorBrush = SolidColor(Cor.destaque),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { aoSalvar(nome.text) }),
            ) { campo ->
                Box(
                    Modifier.heightIn(min = 52.dp).background(Cor.relevo, forma).border(2.dp, Cor.destaque, forma).padding(horizontal = 16.dp),
                    Alignment.CenterStart,
                ) {
                    if (nome.text.isEmpty()) Texto("Nome original", Tipo.corpo, cor = Cor.secundario)
                    campo()
                }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                BotaoSecundario("Cancelar", Modifier.weight(1f), aoTocar = aoFechar)
                BotaoPrincipal("Salvar", null, Modifier.weight(1f)) { aoSalvar(nome.text) }
            }
        }
    }
}

// Início

@Composable
private fun Inicio(
    jogos: List<Jogo>,
    altura: Dp,
    margem: PaddingValues,
    aoJogar: (Jogo) -> Unit,
    aoAbrirOpcoes: (Jogo) -> Unit,
    aoBuscar: () -> Unit,
) {
    val destaque = jogos.ultimoJogado()
    val outros = jogos.filter { it.id != destaque.id }
    val jogados = outros.filter { it.jogadoEm != null }
    val lateral = Modifier.padding(horizontal = margem.lateral)
    val fundoArte = rememberFundo()

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(altura * 0.563f).fonteDoVidro(fundoArte)) {
            Arte(destaque, Alignment.Center)
            Box(
                Modifier.fillMaxWidth().height(margem.calculateTopPadding() + 120.dp).background(
                    Brush.verticalGradient(0f to Cor.fundo.copy(alpha = 0.7f), 0.5f to Cor.fundo.copy(alpha = 0.55f), 1f to Color.Transparent),
                ),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0.4f to Color.Transparent, 0.7f to Cor.fundo.copy(alpha = 0.62f), 1f to Cor.fundo),
                ),
            )
        }
        Column(Modifier.padding(top = margem.calculateTopPadding(), bottom = margem.calculateBottomPadding() + ALTURA_DOCK + 24.dp)) {
            Column(
                lateral.fillMaxWidth().heightIn(min = max(0.dp, altura * 0.636f - margem.calculateTopPadding())),
                Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Texto("Natalic", Tipo.secao)
                    BotaoVidro(fundoArte, R.drawable.ic_search, "Buscar jogo", aoTocar = aoBuscar)
                }
                Column(Modifier.padding(top = 32.dp)) {
                    Texto(if (destaque.jogadoEm != null) "Continuar jogando" else "Pronto para jogar", Tipo.apoioForte, cor = Cor.sobreArte)
                    Texto(destaque.titulo, Tipo.display, Modifier.padding(top = 4.dp).semantics { heading() }, linhas = 2)
                    Texto(quando(destaque.jogadoEm), Tipo.apoio, Modifier.padding(top = 8.dp), Cor.sobreArte)
                    Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
                        BotaoPrincipal("Jogar", R.drawable.ic_play, Modifier.widthIn(min = 176.dp)) { aoJogar(destaque) }
                        BotaoRedondo(R.drawable.ic_ellipsis, "Mais opções de ${destaque.titulo}", 56.dp) { aoAbrirOpcoes(destaque) }
                    }
                }
            }
            if (outros.isNotEmpty()) {
                Texto(
                    if (jogados.isNotEmpty()) "Jogados recentemente" else "Na sua coleção",
                    Tipo.secao, lateral.padding(top = 32.dp, bottom = 14.dp).semantics { heading() },
                )
                LazyRow(contentPadding = PaddingValues(horizontal = margem.lateral), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(jogados.ifEmpty { outros }, { it.id }) { jogo ->
                        Cartao(jogo, 18.dp, { aoJogar(jogo) }, { aoAbrirOpcoes(jogo) }, Modifier.width(128.dp)) {
                            Texto(jogo.titulo, Tipo.apoio, Modifier.padding(top = 8.dp), Cor.sobreArte)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InicioDeitado(
    jogos: List<Jogo>,
    destaque: Jogo,
    altura: Dp,
    margem: PaddingValues,
    aoSelecionar: (Jogo) -> Unit,
    aoJogar: (Jogo) -> Unit,
    aoAbrirOpcoes: (Jogo) -> Unit,
    aoBuscar: () -> Unit,
    aoAjustar: () -> Unit,
) {
    val fundo = rememberFundo()
    val lateral = Modifier.padding(horizontal = margem.lateral)
    Box(Modifier.fillMaxSize().fonteDoVidro(fundo)) {
        Arte(destaque, Alignment.CenterEnd)
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Cor.fundo.copy(alpha = 0.86f), 0.4f to Cor.fundo.copy(alpha = 0.66f), 0.72f to Color.Transparent),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(0.44f to Color.Transparent, 1f to Cor.fundo.copy(alpha = 0.94f))),
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = altura)
            .padding(top = margem.calculateTopPadding(), bottom = margem.calculateBottomPadding()),
        Arrangement.SpaceBetween,
    ) {
        Row(lateral.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Texto("Natalic", Tipo.secao)
            Row(Modifier.vidro(fundo, CircleShape).padding(horizontal = 4.dp)) {
                BotaoIcone(R.drawable.ic_search, "Buscar jogo", aoTocar = aoBuscar)
                BotaoIcone(R.drawable.ic_settings, "Ajustes", aoTocar = aoAjustar)
            }
        }
        Column(lateral.padding(vertical = 8.dp)) {
            Texto(destaque.titulo, Tipo.display, Modifier.widthIn(max = 560.dp).semantics { heading() })
            Texto(quando(destaque.jogadoEm), Tipo.apoio, Modifier.padding(top = 4.dp), Cor.sobreArte)
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp)) {
                BotaoPrincipal("Jogar", R.drawable.ic_play, Modifier.widthIn(min = 152.dp)) { aoJogar(destaque) }
                BotaoVidro(fundo, R.drawable.ic_ellipsis, "Mais opções de ${destaque.titulo}", tamanho = 56.dp) { aoAbrirOpcoes(destaque) }
            }
        }
        LazyRow(
            Modifier.fillMaxWidth().height(128.dp),
            contentPadding = PaddingValues(horizontal = margem.lateral - 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            items(jogos, { it.id }) { jogo ->
                val ativo = jogo.id == destaque.id
                val forma = RoundedCornerShape(if (ativo) 24.dp else 16.dp)
                Box(
                    Modifier.padding(bottom = if (ativo) 0.dp else 6.dp).size(if (ativo) 128.dp else 98.dp)
                        // Com controle, passar pela capa já troca o destaque. O segundo toque joga
                        .onFocusChanged { if (it.isFocused && !ativo) aoSelecionar(jogo) }
                        .toque(forma, rotulo = if (ativo) "Jogar" else "Selecionar") { if (ativo) aoJogar(jogo) else aoSelecionar(jogo) }
                        .then(if (ativo) Modifier.border(3.dp, Cor.destaque, forma).padding(6.dp) else Modifier)
                        .semantics {
                            selected = ativo
                            contentDescription = jogo.titulo
                        },
                ) { Capa(jogo, Modifier.fillMaxSize(), if (ativo) 19.dp else 16.dp) }
            }
        }
    }
}

/** Capa ou última tela do jogo. Sem nenhuma das duas, o ícone sobre as cores dele. */
@Composable
private fun BoxScope.Arte(jogo: Jogo, posicaoDoIcone: Alignment) {
    val arquivo = jogo.imagem
    val imagem = rememberImagem(arquivo)
    val icone = rememberImagem(jogo.icone.takeIf { it.exists() })
    val cores = remember(icone) { coresDoIcone(icone) }
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(cores)))
    if (arquivo != null) {
        if (imagem != null) Image(imagem, null, Modifier.matchParentSize(), Alignment.TopCenter, ContentScale.Crop)
    } else if (icone != null) {
        Image(
            icone, null,
            Modifier.align(posicaoDoIcone).padding(horizontal = 120.dp).fillMaxHeight(0.32f).aspectRatio(1f, matchHeightConstraintsFirst = true),
            filterQuality = FilterQuality.None,
        )
    }
}

// Biblioteca

@Composable
private fun TelaBiblioteca(
    jogos: List<Jogo>,
    busca: String?,
    aoBuscar: (String?) -> Unit,
    filtro: Int,
    aoFiltrar: (Int) -> Unit,
    margem: PaddingValues,
    aoJogar: (Jogo) -> Unit,
    aoAbrirOpcoes: (Jogo) -> Unit,
) {
    val visiveis = remember(jogos, busca, filtro) { filtrar(jogos, busca.orEmpty(), filtro) }
    val teclado = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    LazyVerticalGrid(
        GridCells.Adaptive(140.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            margem.lateral, margem.calculateTopPadding(), margem.lateral,
            max(margem.calculateBottomPadding() + ALTURA_DOCK, teclado) + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item("cabecalho", { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    if (busca == null) {
                        Texto("Biblioteca", Tipo.display, Modifier.weight(1f).semantics { heading() })
                        BotaoRedondo(R.drawable.ic_search, "Buscar jogo") { aoBuscar("") }
                    } else {
                        CampoBusca(busca, aoBuscar, Modifier.weight(1f))
                        BotaoRedondo(R.drawable.ic_x, "Fechar busca") { aoBuscar(null) }
                    }
                }
                Texto(if (jogos.size == 1) "1 jogo" else "${jogos.size} jogos", Tipo.apoio, Modifier.padding(top = 4.dp), Cor.secundario)
                Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                    listOf("Recentes", "A a Z", "Nunca jogados").forEachIndexed { i, nome -> Filtro(nome, filtro == i) { aoFiltrar(i) } }
                }
            }
        }
        if (visiveis.isEmpty()) {
            item("vazio", { GridItemSpan(maxLineSpan) }) {
                val semBusca = busca.isNullOrBlank()
                Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    Texto(if (semBusca) "Tudo já foi jogado" else "Nenhum jogo encontrado", Tipo.secao, linhas = 3, alinhamento = TextAlign.Center)
                    Texto(
                        when {
                            semBusca -> "Os jogos que você ainda não abriu aparecem aqui."
                            filtro == NUNCA_JOGADOS -> "Nenhum dos jogos nunca jogados tem “${busca.trim()}” no nome."
                            else -> "Nenhum jogo tem “${busca.trim()}” no nome."
                        },
                        Tipo.corpo, cor = Cor.secundario, linhas = 5, alinhamento = TextAlign.Center,
                    )
                }
            }
        }
        items(visiveis, { it.id }) { jogo ->
            Cartao(jogo, 20.dp, { aoJogar(jogo) }, { aoAbrirOpcoes(jogo) }) {
                Texto(jogo.titulo, Tipo.rotulo, Modifier.padding(top = 10.dp))
                Texto(quando(jogo.jogadoEm), Tipo.apoio, cor = Cor.secundario)
            }
        }
    }
}

@Composable
private fun CampoBusca(busca: String, aoMudar: (String) -> Unit, modifier: Modifier) {
    val teclado = LocalSoftwareKeyboardController.current
    BasicTextField(
        busca, aoMudar,
        modifier.focoInicial().semantics { contentDescription = "Buscar jogo" },
        textStyle = Tipo.corpo.copy(color = Cor.texto),
        singleLine = true,
        cursorBrush = SolidColor(Cor.destaque),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { teclado?.hide() }),
    ) { campo ->
        Row(
            Modifier.heightIn(min = 48.dp).background(Cor.superficie, CircleShape).padding(horizontal = 16.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icone(R.drawable.ic_search, null, cor = Cor.secundario, tamanho = 20.dp)
            Box(Modifier.weight(1f)) {
                if (busca.isEmpty()) Texto("Buscar jogo", Tipo.corpo, cor = Cor.secundario)
                campo()
            }
        }
    }
}

@Composable
private fun Filtro(nome: String, ativo: Boolean, aoTocar: () -> Unit) = Box(
    Modifier.toque(CircleShape, Role.Tab, aoTocar = aoTocar).semantics { selected = ativo }.heightIn(min = 48.dp),
    Alignment.Center,
) {
    Box(
        Modifier.heightIn(min = 40.dp).background(if (ativo) Cor.texto else Cor.superficie, CircleShape).padding(horizontal = 18.dp),
        Alignment.Center,
    ) { Texto(nome, Tipo.apoioForte, cor = if (ativo) Cor.sobreClaro else Cor.sobreArte) }
}

/** Capa com legenda. Toque joga, toque longo abre as opções. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cartao(
    jogo: Jogo,
    raio: Dp,
    aoJogar: () -> Unit,
    aoAbrirOpcoes: () -> Unit,
    modifier: Modifier = Modifier,
    legenda: @Composable () -> Unit,
) {
    val interacao = remember { MutableInteractionSource() }
    val pressionado by interacao.collectIsPressedAsState()
    val focado by interacao.collectIsFocusedAsState()
    Column(
        modifier.alpha(if (pressionado) 0.7f else 1f).combinedClickable(
            interacao, null, role = Role.Button, onClickLabel = "Jogar", onLongClickLabel = "Mais opções",
            onLongClick = aoAbrirOpcoes, onClick = aoJogar,
        ),
    ) {
        val foco = if (focado) Modifier.border(3.dp, Cor.destaque, RoundedCornerShape(raio)) else Modifier
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Capa(jogo, Modifier.fillMaxSize(), raio)
            Box(Modifier.fillMaxSize().then(foco))
        }
        legenda()
    }
}

// Primeiro uso

@Composable
private fun PrimeiroUso(deitado: Boolean, altura: Dp, margem: PaddingValues, aoAdicionar: () -> Unit) {
    val fundo = rememberFundo()
    Box(
        Modifier.fillMaxSize().fonteDoVidro(fundo)
            .background(Brush.verticalGradient(0f to Color(0xFF263145), 0.56f to Cor.fundo)),
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = altura).padding(margem),
        Arrangement.SpaceBetween, Alignment.CenterHorizontally,
    ) {
        Texto("Natalic", Tipo.secao, Modifier.fillMaxWidth().padding(vertical = 11.dp))
        if (deitado) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(48.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Telas(fundo)
                Convite(Modifier.weight(1f, fill = false), aoAdicionar)
            }
        } else {
            Telas(fundo)
            Spacer(Modifier.height(altura * 0.11f))
            Convite(Modifier, aoAdicionar)
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** As duas telas do console, só como ilustração. */
@Composable
private fun Telas(fundo: Fundo) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for (deBaixo in listOf(false, true)) {
        Box(Modifier.size(160.dp, 116.dp).vidro(fundo, RoundedCornerShape(24.dp)).padding(13.dp)) {
            Box(
                Modifier.fillMaxSize().background(
                    if (deBaixo) Cor.destaque.copy(alpha = 0.12f) else Cor.relevo, RoundedCornerShape(14.dp),
                ),
                Alignment.Center,
            ) { if (deBaixo) Icone(R.drawable.ic_plus, null, cor = Cor.destaque, tamanho = 36.dp) }
        }
    }
}

@Composable
private fun Convite(modifier: Modifier, aoAdicionar: () -> Unit) = Column(modifier.widthIn(max = 364.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Texto("Sua coleção começa aqui", Tipo.titulo, Modifier.semantics { heading() }, linhas = 3, alinhamento = TextAlign.Center)
    Texto(
        "Escolha um arquivo .nds do celular. O Natalic guarda uma cópia para você jogar.",
        Tipo.corpo, Modifier.padding(top = 12.dp).widthIn(max = 330.dp), Cor.secundario, 6, TextAlign.Center,
    )
    BotaoPrincipal("Adicionar jogo", R.drawable.ic_plus, Modifier.padding(top = 32.dp).widthIn(min = 260.dp), aoAdicionar)
    Texto("Não precisa de BIOS", Tipo.apoio, Modifier.padding(top = 16.dp), Cor.secundario)
}

// Ajustes

@Composable
private fun Ajustes(estado: EstadoLauncher, margem: PaddingValues, aoAbrirSkins: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(margem).padding(bottom = ALTURA_DOCK + 24.dp).widthIn(max = 600.dp),
) {
    val forma = RoundedCornerShape(20.dp)
    Texto("Ajustes", Tipo.display, Modifier.semantics { heading() })
    Row(
        Modifier.padding(top = 24.dp).fillMaxWidth().toque(forma, aoTocar = aoAbrirSkins).background(Cor.superficie).padding(20.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        fun nome(deitado: Boolean) = estado.skins.find { it.first == estado.skinPadrao[deitado] }?.second?.nome ?: "Natalic"
        Column(Modifier.weight(1f)) {
            Texto("Temas", Tipo.rotulo)
            val resumo = if (nome(false) == nome(true)) nome(false) else "${nome(false)} em pé, ${nome(true)} deitado"
            Texto(resumo, Tipo.apoio, cor = Cor.secundario, linhas = 3)
        }
        Icone(R.drawable.ic_chevron_right, null, cor = Cor.secundario, tamanho = 24.dp)
    }
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth()
            .toque(forma, Role.Switch) { estado.vibrar = !estado.vibrar }
            .semantics { toggleableState = ToggleableState(estado.vibrar) }
            .background(Cor.superficie).padding(20.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Texto("Vibração", Tipo.rotulo)
            Texto("Vibrar ao tocar nos controles da tela", Tipo.apoio, cor = Cor.secundario, linhas = 3)
        }
        Chave(estado.vibrar)
    }
    Texto("Sobre", Tipo.secao, Modifier.padding(top = 32.dp, bottom = 12.dp).semantics { heading() })
    Column(Modifier.fillMaxWidth().background(Cor.superficie, forma).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Linha("Versão", BuildConfig.VERSION_NAME)
        Linha("Natalic", "GPL-3.0")
        Linha("melonDS DS", "GPL-3.0")
        Linha("LibretroDroid", "GPL-3.0")
        Linha("Temas oficiais do Manic EMU", "CC BY 4.0")
        Linha("Fonte Figtree", "OFL 1.1")
        Linha("Ícones Lucide", "ISC")
    }
}

@Composable
private fun Linha(nome: String, valor: String) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Texto(nome, Tipo.corpo, Modifier.weight(1f), linhas = 2)
    Texto(valor, Tipo.apoio, cor = Cor.secundario)
}

// Peças

@Composable
private fun Dock(fundo: Fundo, aba: Int, modifier: Modifier, aoAdicionar: () -> Unit, aoTrocar: (Int) -> Unit) =
    Row(modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f, fill = false).widthIn(max = 288.dp).heightIn(min = 64.dp).vidro(fundo, RoundedCornerShape(32.dp)).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Aba(R.drawable.ic_house, "Início", aba == INICIO) { aoTrocar(INICIO) }
            Aba(R.drawable.ic_library, "Biblioteca", aba == BIBLIOTECA) { aoTrocar(BIBLIOTECA) }
            Aba(R.drawable.ic_settings, "Ajustes", aba == AJUSTES) { aoTrocar(AJUSTES) }
        }
        BotaoVidro(fundo, R.drawable.ic_plus, "Adicionar jogo", tamanho = 64.dp, aoTocar = aoAdicionar)
    }

@Composable
private fun RowScope.Aba(@DrawableRes icone: Int, nome: String, ativa: Boolean, aoTocar: () -> Unit) {
    val cor = if (ativa) Cor.destaque else Cor.sobreArte
    Column(
        Modifier.weight(1f).toque(RoundedCornerShape(26.dp), Role.Tab, aoTocar = aoTocar).semantics { selected = ativa }
            .background(if (ativa) Color.White.copy(alpha = 0.12f) else Color.Transparent).heightIn(min = 52.dp).padding(vertical = 5.dp),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icone(icone, null, cor = cor)
        Texto(nome, Tipo.legenda, cor = cor)
    }
}

@Composable
private fun BotaoIcone(@DrawableRes icone: Int, descricao: String, modifier: Modifier = Modifier, tamanho: Dp = 48.dp, aoTocar: () -> Unit) =
    Box(Modifier.size(tamanho).toque(CircleShape, aoTocar = aoTocar).then(modifier), Alignment.Center) { Icone(icone, descricao) }

/** Como o [BotaoVidro], para fundos lisos, onde não há o que desfocar. */
@Composable
private fun BotaoRedondo(@DrawableRes icone: Int, descricao: String, tamanho: Dp = 48.dp, aoTocar: () -> Unit) =
    BotaoIcone(icone, descricao, Modifier.background(Cor.superficie).border(1.dp, Cor.borda, CircleShape), tamanho, aoTocar)

/** Prende o foco e o leitor de tela no [Dialogo]. O visual, inclusive o véu, continua sendo o do app. */
@Composable
internal fun Janela(aoFechar: () -> Unit, conteudo: @Composable () -> Unit) =
    Dialog(aoFechar, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val janela = (LocalView.current.parent as DialogWindowProvider).window
        SideEffect {
            janela.setWindowAnimations(0)
            janela.setDimAmount(0f)
        }
        conteudo()
    }

@Composable
internal fun Modifier.focoInicial(): Modifier {
    val foco = remember { FocusRequester() }
    LaunchedEffect(foco) { foco.requestFocus() }
    return focusRequester(foco)
}

private val PaddingValues.lateral get() = calculateStartPadding(LayoutDirection.Ltr)

// Regras

private fun List<Jogo>.ultimoJogado() = firstOrNull { it.jogadoEm != null } ?: first()

private fun semAcento(texto: String) =
    Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(portugues)

/** [jogos] já chega do mais recente para o mais antigo. */
internal fun filtrar(jogos: List<Jogo>, busca: String, filtro: Int): List<Jogo> {
    val procurado = semAcento(busca.trim())
    val achados = jogos.filter { procurado in semAcento(it.titulo) }
    return when (filtro) {
        A_A_Z -> achados.sortedWith(compareBy(Collator.getInstance(portugues)) { it.titulo })
        NUNCA_JOGADOS -> achados.filter { it.jogadoEm == null }
        else -> achados
    }
}

internal fun quando(instante: Long?, hoje: LocalDate = LocalDate.now(), fuso: ZoneId = ZoneId.systemDefault()): String {
    if (instante == null) return "Nunca jogado"
    val data = Instant.ofEpochMilli(instante).atZone(fuso)
    val formato = when (data.toLocalDate()) {
        hoje -> "'Hoje,' HH:mm"
        hoje.minusDays(1) -> "'Ontem,' HH:mm"
        else -> "d MMM yyyy"
    }
    return DateTimeFormatter.ofPattern(formato, portugues).format(data)
}
