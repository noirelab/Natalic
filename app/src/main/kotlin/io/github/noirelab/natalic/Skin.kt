package io.github.noirelab.natalic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.IntBuffer
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipException
import java.util.zip.ZipFile
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** O que um botão de skin faz além de apertar teclas do DS. */
enum class AcaoSkin { MENU, ALTERNAR_VELOCIDADE, ACELERAR, SALVAR, CARREGAR }

enum class TipoItem { BOTAO, DIRECIONAL, TOQUE }

/** Áreas de 0 a 1 em relação à skin. [toque] é a [area] com a folga definida pelo autor. */
class ItemSkin(
    val tipo: TipoItem,
    val teclas: Set<Int>,
    val acao: AcaoSkin?,
    val area: Rect,
    val toque: Rect,
    val imagem: String?,
    val imagemPressionada: String?,
    /** Alavanca que acompanha o dedo, e o tamanho dela. */
    val alavanca: String?,
    val tamanhoAlavanca: Size,
)

/** Parte da imagem do DS (as duas telas empilhadas) e onde ela aparece na skin, de 0 a 1. */
class TelaSkin(val origem: Rect, val destino: Rect)

class VersaoSkin(val tamanho: Size, val fundo: String?, val itens: List<ItemSkin>, val telas: List<TelaSkin>) {
    /** Maior área com a proporção da skin, centralizada na tela do aparelho. */
    fun encaixar(tela: Size): Rect {
        val escala = minOf(tela.width / tamanho.width, tela.height / tamanho.height)
        val ajustada = Size(tamanho.width * escala, tamanho.height * escala)
        return Rect(Offset((tela.width - ajustada.width) / 2, (tela.height - ajustada.height) / 2), ajustada)
    }

    /** Se a skin não traz as quatro ações, o app mostra a barra inteira, para ela ser igual em todos os temas. */
    val acoesQueFaltam: Set<AcaoSkin> = itens.mapNotNull { if (it.acao == AcaoSkin.ACELERAR) AcaoSkin.ALTERNAR_VELOCIDADE else it.acao }
        .let { if (it.containsAll(ACOES)) emptySet() else ACOES }

    /** Como [encaixar], mas sem deixar [acoes] cobrir uma tela ou um botão: primeiro desce a skin, e só encolhe se não bastar. */
    fun encaixar(tela: Size, acoes: List<BotaoAcao>): Rect {
        val inteira = encaixar(tela)
        val embaixo = inteira.translate(0f, inteira.top)
        val ocupado = telas.map { it.destino } + itens.map { it.area }
        return listOf(inteira, embaixo).firstOrNull { encaixe -> acoes.none { acao -> ocupado.any { it.em(encaixe).overlaps(acao.area) } } }
            ?: acoes.maxOf { it.area.bottom }.let { barra -> encaixar(Size(tela.width, tela.height - barra)).translate(0f, barra) }
    }

    /** Onde fica a tela de toque do DS (a metade de baixo do quadro) com a skin encaixada em [encaixe]. */
    fun telaDeToque(encaixe: Rect): Rect? = telas.lastOrNull { it.origem.bottom > 0.5f }?.let { tela ->
        val corte = ((0.5f - tela.origem.top) / tela.origem.height).coerceIn(0f, 1f)
        tela.destino.copy(top = tela.destino.top + tela.destino.height * corte).em(encaixe)
    }

    /** O botão ou direcional sob um dedo em [ponto]. Entre áreas sobrepostas, vale a mais próxima. */
    fun itemEm(encaixe: Rect, ponto: Offset): ItemSkin? {
        val sob = itens.filter { it.tipo != TipoItem.TOQUE && it.toque.em(encaixe).contains(ponto) }
        return (sob.filter { it.area.em(encaixe).contains(ponto) }.ifEmpty { sob })
            .minByOrNull { (it.area.em(encaixe).center - ponto).getDistance() }
    }

    fun teclasEm(encaixe: Rect, ponto: Offset): Set<Int> = itemEm(encaixe, ponto)?.let {
        if (it.tipo == TipoItem.DIRECIONAL) direcoes(it.area.em(encaixe), ponto) else it.teclas
    }.orEmpty()
}

/** Converte uma área de 0 a 1 para as medidas de [espaco]. */
fun Rect.em(espaco: Rect) = Rect(
    espaco.left + left * espaco.width, espaco.top + top * espaco.height,
    espaco.left + right * espaco.width, espaco.top + bottom * espaco.height,
)

class SkinInvalida(mensagem: String) : Exception(mensagem)

/** Skin no formato do Manic EMU (.manicskin) e do Delta (.deltaskin): um zip com info.json e imagens. */
class Skin private constructor(val nome: String, private val versoes: Map<String, VersaoSkin>) {

    /** A versão feita para o aparelho, ou a mais próxima com a mesma orientação. Nulo se a skin não cobre a orientação. */
    fun versao(deitado: Boolean, tablet: Boolean): VersaoSkin? {
        val orientacao = if (deitado) "landscape" else "portrait"
        val celular = listOf("iphone/edgeToEdge", "iphone/standard")
        val ordem = if (tablet) listOf("ipad/standard") + celular else celular + "ipad/standard"
        return ordem.firstNotNullOfOrNull { versoes["$it/$orientacao"] }
    }

    companion object {
        private val JOGOS_DS = setOf("public.aoshuang.game.ds", "com.rileytestut.delta.game.ds")
        private const val MAIS_ITENS = 200
        private const val MAIOR_MEDIDA = 100_000f

        fun ler(json: String): Skin = try {
            val info = JSONObject(json)
            if (info.getString("gameTypeIdentifier") !in JOGOS_DS) throw SkinInvalida("Este tema é de outro console, não de Nintendo DS.")
            val versoes = buildMap {
                val aparelhos = info.getJSONObject("representations")
                for (aparelho in listOf("iphone", "ipad")) {
                    val telas = aparelhos.optJSONObject(aparelho) ?: continue
                    // Skins antigas não separam o tipo de tela
                    val antiga = telas.has("portrait") || telas.has("landscape")
                    for (tipo in listOf("standard", "edgeToEdge")) {
                        val orientacoes = (if (antiga && tipo == "standard") telas else telas.optJSONObject(tipo)) ?: continue
                        for (orientacao in listOf("portrait", "landscape")) {
                            orientacoes.optJSONObject(orientacao)?.let { put("$aparelho/$tipo/$orientacao", versao(it, orientacao == "landscape")) }
                        }
                    }
                }
            }
            if (versoes.isEmpty()) throw SkinInvalida("Este tema não tem uma versão para celular.")
            Skin(info.getString("name").trim().ifEmpty { "Sem nome" }.take(80), versoes)
        } catch (erro: JSONException) {
            throw SkinInvalida("O arquivo de configuração do tema está incompleto ou corrompido.").apply { initCause(erro) }
        } catch (erro: StackOverflowError) {
            // O leitor de JSON é recursivo: milhares de níveis só aparecem em arquivo feito para derrubar o app
            throw SkinInvalida("O arquivo de configuração do tema está corrompido.").apply { initCause(erro) }
        }

        private fun versao(dados: JSONObject, deitado: Boolean): VersaoSkin {
            val medida = dados.getJSONObject("mappingSize")
            val tamanho = Size(medida.numero("width"), medida.numero("height"))
            // Uma proporção absurda estoura as medidas da prévia e fecha a tela em que o tema seria excluído
            if (tamanho.width < 1 || tamanho.height < 1 || tamanho.width / tamanho.height !in 0.2f..5f) throw SkinInvalida("O tema informa um tamanho de tela inválido.")
            val folgaGeral = dados.optJSONObject("extendedEdges")
            val itens = dados.optJSONArray("items").objetos().also {
                if (it.size > MAIS_ITENS) throw SkinInvalida("Este tema tem botões demais.")
            }.mapNotNull { item(it, tamanho, folgaGeral) }
            val imagens = dados.optJSONObject("assets")
            val fundo = listOf("resizable", "large", "medium", "small").firstNotNullOfOrNull { imagens?.texto(it) }
            return VersaoSkin(tamanho, fundo, itens, telas(dados, tamanho, itens, deitado))
        }

        private fun telas(dados: JSONObject, tamanho: Size, itens: List<ItemSkin>, deitado: Boolean): List<TelaSkin> {
            val completa = Rect(0f, 0f, 1f, 1f)
            dados.optJSONObject("gameScreenFrame")?.let { return listOf(TelaSkin(completa, it.area().relativa(tamanho))) }
            val telas = dados.optJSONArray("screens").objetos().take(8).mapNotNull { tela ->
                val destino = tela.optJSONObject("outputFrame")?.area() ?: return@mapNotNull null
                val origem = tela.optJSONObject("inputFrame")?.area()?.relativa(Size(256f, 384f)) ?: completa
                TelaSkin(
                    origem.intersect(completa).takeIf { it.width > 0 && it.height > 0 } ?: return@mapNotNull null,
                    // Com placement "app", a posição já vem de 0 a 1
                    if (tela.optString("placement") == "app") destino else destino.relativa(tamanho),
                )
            }.filter { it.destino.width > 0 && it.destino.height > 0 }
            // Sem posição definida, o app escolhe: acima dos controles em pé, tela inteira deitado
            return telas.ifEmpty {
                val base = itens.filter { it.tipo != TipoItem.TOQUE }.minOfOrNull { it.area.top }?.takeIf { it > 0.2f }
                listOf(TelaSkin(completa, Rect(0f, 0f, 1f, if (deitado) 1f else base ?: 1f)))
            }
        }

        private fun item(dados: JSONObject, tamanho: Size, folgaGeral: JSONObject?): ItemSkin? {
            val area = dados.optJSONObject("frame")?.area() ?: return null
            if (area.width <= 0 || area.height <= 0) return null
            val folga = dados.optJSONObject("extendedEdges")
            fun margem(lado: String) = (folga?.optDouble(lado, Double.NaN)?.takeIf { it.isFinite() }
                ?: folgaGeral?.optDouble(lado, 0.0)?.takeIf { it.isFinite() } ?: 0.0).toFloat()
            val toque = Rect(area.left - margem("left"), area.top - margem("top"), area.right + margem("right"), area.bottom + margem("bottom"))

            val lista = dados.optJSONArray("inputs")
            val mapa = dados.optJSONObject("inputs")
            val entradas = lista?.let { l -> (0 until l.length()).map { l.optString(it) } }.orEmpty()
            val teclas = entradas.mapNotNull(TECLAS::get).toSet()
            val acao = entradas.firstNotNullOfOrNull(ACOES::get)
            val tipo = when {
                mapa?.has("up") == true -> TipoItem.DIRECIONAL
                mapa?.has("x") == true -> TipoItem.TOQUE
                teclas.isNotEmpty() || acao != null -> TipoItem.BOTAO
                // Recursos do Manic que o Natalic não tem ficam sem ação, e sem botão enganoso
                else -> return null
            }
            val imagens = dados.optJSONObject("asset")
            val alavanca = dados.optJSONObject("thumbstick")
            return ItemSkin(
                tipo, teclas, acao, area.relativa(tamanho), toque.relativa(tamanho),
                imagens?.texto("normal"), imagens?.texto("selected"), alavanca?.texto("name"),
                alavanca?.let { Size(it.numero("width") / tamanho.width, it.numero("height") / tamanho.height) } ?: Size.Zero,
            )
        }

        private val TECLAS = mapOf(
            "a" to KeyEvent.KEYCODE_BUTTON_A, "b" to KeyEvent.KEYCODE_BUTTON_B,
            "x" to KeyEvent.KEYCODE_BUTTON_X, "y" to KeyEvent.KEYCODE_BUTTON_Y,
            "l" to KeyEvent.KEYCODE_BUTTON_L1, "r" to KeyEvent.KEYCODE_BUTTON_R1,
            "start" to KeyEvent.KEYCODE_BUTTON_START, "select" to KeyEvent.KEYCODE_BUTTON_SELECT,
            "up" to KeyEvent.KEYCODE_DPAD_UP, "down" to KeyEvent.KEYCODE_DPAD_DOWN,
            "left" to KeyEvent.KEYCODE_DPAD_LEFT, "right" to KeyEvent.KEYCODE_DPAD_RIGHT,
        )
        private val ACOES = mapOf(
            "menu" to AcaoSkin.MENU, "toggleFastForward" to AcaoSkin.ALTERNAR_VELOCIDADE, "fastForward" to AcaoSkin.ACELERAR,
            "quickSave" to AcaoSkin.SALVAR, "quickLoad" to AcaoSkin.CARREGAR,
        )

        private fun JSONArray?.objetos(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)
        private fun JSONObject.texto(chave: String): String? = (opt(chave) as? String)?.ifEmpty { null }
        private fun JSONObject.numero(chave: String): Float =
            getDouble(chave).toFloat().takeIf { it in -MAIOR_MEDIDA..MAIOR_MEDIDA } ?: throw JSONException("$chave não é um número válido")

        private fun JSONObject.area(): Rect = Rect(Offset(numero("x"), numero("y")), Size(numero("width"), numero("height")))
        private fun Rect.relativa(total: Size) = Rect(left / total.width, top / total.height, right / total.width, bottom / total.height)
    }
}

/** Escolha explícita do visual do app, para um jogo não seguir a skin padrão. */
const val SKIN_NATALIC = "natalic"

/** Skins que acompanham o app, em assets/skins: as oficiais do Manic EMU e as rosas do Natalic. A chave é o SHA-256. */
val SKINS_EMBUTIDAS = mapOf(
    "6ff544f2c1c896df5896387196e4a123b9a40c256bd3a8c0ec5b49ee83209fd1" to "DS.manicskin",
    "63184a8618c7dfd01427ce952849af60cb30dcbbcba5b8e956f17cd519e54fc0" to "DS_FLEX.manicskin",
    "37b5b9bd9f065bc45c7f473875640dc68ef3ea3275f1e8c0016551c277163647" to "NATALIC_clarinho.manicskin",
    "c9fa87b44777c367936d6baaf9a4dde4e864c903fed17d1453b1d534915b81f8" to "NATALIC_medio.manicskin",
    "8007fe9a3bd984a67929e18b3fba0a65a05fde50d8a2aae8e4b2fb2df71b2085" to "NATALIC_forte.manicskin",
)

/** Versões antigas de skins embutidas e a que ficou no lugar. Quem as escolheu passa para a nova. */
private val SKINS_SUBSTITUIDAS = mapOf(
    "ebd3a2c6b08928d591b29f69a8fe36baa4af4d08393c0cb892c14467a567bb75" to "NATALIC_clarinho.manicskin",
    "89d8d4059b38fa44e5c00077a28477709fc3a93ab8b33c8596273bdec7794df4" to "NATALIC_medio.manicskin",
    "44975c35958c9467be865a6c53e1fa44376eaef127b2d0d992245ddfc58215aa" to "NATALIC_forte.manicskin",
).mapValues { (_, nome) -> SKINS_EMBUTIDAS.entries.first { it.value == nome }.key }

/** Em uma cor já multiplicada, nenhum canal passa do alfa. Pixels no formato da memória, com o alfa no byte alto. */
internal fun semMultiplicar(pixels: IntArray): Boolean = pixels.any {
    maxOf(it and 0xFF, it ushr 8 and 0xFF, it ushr 16 and 0xFF) > it ushr 24
}

/** Skins importadas, uma por arquivo, com o SHA-256 no nome. O zip nunca é extraído para o disco. */
class ArquivosSkin(private val raiz: File) {
    constructor(context: Context) : this(File(context.filesDir, "skins"))

    init {
        raiz.mkdirs()
    }

    /** Apaga cópias interrompidas. Chamar uma vez, ao abrir o app, antes de qualquer importação. */
    fun limparRestos() {
        raiz.listFiles { f -> f.name.startsWith("importando") }.orEmpty().forEach { it.delete() }
    }

    fun instalarEmbutidas(context: Context) {
        for ((id, nome) in SKINS_EMBUTIDAS) if (!File(raiz, "$id.skin").exists()) context.assets.open("skins/$nome").use(::importar)
        for (antiga in SKINS_SUBSTITUIDAS.keys) File(raiz, "$antiga.skin").delete()
    }

    /** Skin escolhida em cada orientação (a chave diz se é deitado), para um jogo ou, sem ele, a padrão. */
    fun escolhas(jogo: Jogo?): Map<Boolean, String> {
        val dados = lerPropriedades(arquivoDeEscolhas(jogo))
        return buildMap { for (deitado in listOf(false, true)) dados.getProperty(chave(deitado))?.let { put(deitado, SKINS_SUBSTITUIDAS[it] ?: it) } }
    }

    /** Com [id] nulo, o jogo volta a seguir a padrão. */
    fun escolher(jogo: Jogo?, deitado: Boolean, id: String?) {
        val novas = escolhas(jogo).toMutableMap().apply { if (id == null) remove(deitado) else put(deitado, id) }
        Properties().apply { novas.forEach { (chave, valor) -> setProperty(chave(chave), valor) } }.gravarEm(arquivoDeEscolhas(jogo))
    }

    /** A skin que vale ao jogar, ou nulo para o visual do Natalic. */
    fun daVez(jogo: Jogo, deitado: Boolean): Pair<String, Skin>? {
        val id = escolhas(jogo)[deitado] ?: escolhas(null)[deitado] ?: return null
        return abrir(id)?.let { id to it }
    }

    private fun arquivoDeEscolhas(jogo: Jogo?) = File(jogo?.pasta ?: raiz, "skins.properties")

    private fun chave(deitado: Boolean) = if (deitado) "deitado" else "em_pe"

    fun listar(): List<Pair<String, Skin>> = raiz.listFiles { f -> f.extension == "skin" }.orEmpty()
        .mapNotNull { arquivo -> abrir(arquivo.nameWithoutExtension)?.let { arquivo.nameWithoutExtension to it } }
        .sortedBy { it.second.nome.lowercase() }

    /** Nulo quando a skin foi excluída ou o arquivo se corrompeu: quem chama volta ao visual padrão. */
    fun abrir(id: String): Skin? {
        val arquivo = arquivo(id)?.takeIf { it.exists() } ?: return null
        return try {
            lerArquivo(arquivo)
        } catch (erro: SkinInvalida) {
            android.util.Log.w("Natalic", "Skin $id não pôde ser lida", erro)
            null
        }
    }

    fun importar(context: Context, uri: Uri): String =
        (context.contentResolver.openInputStream(uri) ?: throw SkinInvalida("Não consegui abrir o arquivo.")).use(::importar)

    fun importar(origem: InputStream): String {
        val provisorio = File.createTempFile("importando", ".tmp", raiz)
        try {
            val resumo = MessageDigest.getInstance("SHA-256")
            provisorio.outputStream().use { saida ->
                val bloco = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val lidos = origem.read(bloco)
                    if (lidos < 0) break
                    total += lidos
                    if (total > MAIOR_SKIN) throw SkinInvalida("Este arquivo é grande demais para ser um tema.")
                    resumo.update(bloco, 0, lidos)
                    saida.write(bloco, 0, lidos)
                }
                saida.fd.sync()
            }
            lerArquivo(provisorio)
            val id = resumo.digest().joinToString("") { "%02x".format(it) }
            if (!provisorio.renameTo(File(raiz, "$id.skin"))) throw IOException("não foi possível guardar a skin")
            return id
        } finally {
            provisorio.delete()
        }
    }

    fun excluir(id: String) {
        arquivo(id)?.delete()
    }

    /** Desenha a imagem [nome] da skin com até [largura] x [altura] pixels. Nulo se ela faltar ou estiver corrompida. */
    fun imagem(context: Context, id: String, nome: String, largura: Int, altura: Int): Bitmap? {
        val arquivo = arquivo(id)?.takeIf { it.exists() } ?: return null
        if (largura <= 0 || altura <= 0) return null
        return try {
            val dados = ZipFile(arquivo).use { it.conteudo(nome, MAIOR_IMAGEM) } ?: return null
            if (nome.endsWith(".pdf", ignoreCase = true)) pdf(context, dados, largura, altura) else foto(dados, largura, altura)
        } catch (erro: IOException) {
            android.util.Log.w("Natalic", "Imagem $nome da skin $id não pôde ser lida", erro)
            null
        } catch (erro: SkinInvalida) {
            android.util.Log.w("Natalic", "Imagem $nome da skin $id é grande demais", erro)
            null
        } catch (erro: SecurityException) {
            android.util.Log.w("Natalic", "PDF $nome da skin $id tem senha", erro)
            null
        } catch (erro: IllegalStateException) {
            android.util.Log.w("Natalic", "PDF $nome da skin $id está corrompido", erro)
            null
        }
    }

    private fun pdf(context: Context, dados: ByteArray, largura: Int, altura: Int): Bitmap? {
        // O leitor de PDF do Android só aceita arquivo de verdade, não memória
        val temporario = File.createTempFile("skin", ".pdf", context.cacheDir)
        try {
            temporario.writeBytes(dados)
            PdfRenderer(ParcelFileDescriptor.open(temporario, ParcelFileDescriptor.MODE_READ_ONLY)).use { documento ->
                if (documento.pageCount == 0) return null
                documento.openPage(0).use { pagina ->
                    val imagem = Bitmap.createBitmap(largura, altura, Bitmap.Config.ARGB_8888)
                    pagina.render(imagem, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return corrigirTransparencia(imagem)
                }
            }
        } finally {
            temporario.delete()
        }
    }

    /**
     * O PdfRenderer grava a cor sem multiplicar pela transparência, mas o Bitmap a lê como já multiplicada.
     * Sem isto, partes transparentes que guardam branco clareiam o que está atrás.
     */
    private fun corrigirTransparencia(imagem: Bitmap): Bitmap {
        val pixels = IntArray(imagem.width * imagem.height)
        imagem.copyPixelsToBuffer(IntBuffer.wrap(pixels))
        if (!semMultiplicar(pixels)) return imagem
        // Na memória a ordem é RGBA, e createBitmap espera ARGB e multiplica por conta própria
        for (i in pixels.indices) {
            val p = pixels[i]
            pixels[i] = (p and 0xFF00FF00.toInt()) or (p and 0xFF shl 16) or (p ushr 16 and 0xFF)
        }
        return Bitmap.createBitmap(pixels, imagem.width, imagem.height, Bitmap.Config.ARGB_8888)
    }

    private fun foto(dados: ByteArray, largura: Int, altura: Int): Bitmap? {
        val opcoes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(dados, 0, dados.size, opcoes)
        var reducao = 1
        // A segunda condição segura imagens muito compridas, que caberiam no zip mas não na memória
        while (
            (opcoes.outWidth / (reducao * 2) >= largura && opcoes.outHeight / (reducao * 2) >= altura) ||
            opcoes.outWidth.toLong() * opcoes.outHeight / reducao / reducao > MAIS_PIXELS
        ) reducao *= 2
        opcoes.inSampleSize = reducao
        opcoes.inJustDecodeBounds = false
        val imagem = BitmapFactory.decodeByteArray(dados, 0, dados.size, opcoes) ?: return null
        // Quem chama limita a memória pelo tamanho pedido, então a imagem não pode ficar maior que ele
        return Bitmap.createScaledBitmap(imagem, minOf(imagem.width, largura), minOf(imagem.height, altura), true)
    }

    private fun arquivo(id: String): File? = id.takeIf { it.matches(Regex("[0-9a-f]{64}")) }?.let { File(raiz, "$it.skin") }

    private fun lerArquivo(arquivo: File): Skin = try {
        ZipFile(arquivo).use { zip ->
            val info = zip.conteudo("info.json", MAIOR_INFO) ?: throw SkinInvalida("Este arquivo não é um tema do Manic EMU nem do Delta.")
            Skin.ler(info.decodeToString().removePrefix("\uFEFF"))
        }
    } catch (erro: ZipException) {
        throw SkinInvalida("Este arquivo não é um tema do Manic EMU nem do Delta.").apply { initCause(erro) }
    } catch (erro: IOException) {
        throw SkinInvalida("Não consegui ler este tema.").apply { initCause(erro) }
    }

    /** Limita o que é lido de fato: o tamanho declarado no zip pode mentir. */
    private fun ZipFile.conteudo(nome: String, limite: Int): ByteArray? {
        val entrada = getEntry(nome) ?: return null
        val saida = java.io.ByteArrayOutputStream()
        getInputStream(entrada).use { origem ->
            val bloco = ByteArray(64 * 1024)
            while (true) {
                val lidos = origem.read(bloco)
                if (lidos < 0) return saida.toByteArray()
                if (saida.size() + lidos > limite) throw SkinInvalida("Um arquivo dentro do tema é grande demais.")
                saida.write(bloco, 0, lidos)
            }
        }
    }

    private companion object {
        const val MAIOR_SKIN = 100L * 1024 * 1024
        const val MAIOR_INFO = 2 * 1024 * 1024
        const val MAIOR_IMAGEM = 40 * 1024 * 1024
        const val MAIS_PIXELS = 16L * 1024 * 1024
    }
}
