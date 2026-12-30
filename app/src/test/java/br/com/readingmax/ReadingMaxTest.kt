package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import br.com.readingmax.domain.*
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import br.com.readingmax.ui.writePng
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingMaxTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val repository get() = (compose.activity.application as ReadingApplication).repository

    @After fun closeDatabase() {
        val app = compose.activity.application as ReadingApplication
        compose.activityRule.scenario.close()
        app.database.close()
        app.deleteDatabase("reading-max.db")
    }

    private fun await(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        await(text)
        compose.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun tab(label: String) {
        await(label)
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    private fun icon(label: String) {
        compose.onNodeWithContentDescription(label).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun seedBooks(count: Int = 1) {
        val titles = listOf("O vale dos girassóis", "As cartas de Clara", "Tempo de maré", "Casa do vento",
            "O último trem", "Amanhã", "Caderno de estrelas", "Fronteiras", "O jardim de areia")
        runBlocking {
            repository.setPlan(Plan(name = "Bruno", genres = "Romance", previousBooks = 8))
            titles.take(count).forEachIndexed { i, title ->
                val book = Book(title = title, author = "Maria Campos", length = 196 + 35 * i)
                repository.saveBook(book, Reading(bookId = book.id, status = ReadingStatus.READING))
            }
        }
        await("Leitura de hoje")
        assertEquals(count, runBlocking { repository.snapshot().books.size })
    }

    private fun enter(label: String, value: String) {
        compose.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextReplacement(value)
    }

    private fun capture(name: String) {
        val bitmap = compose.runOnIdle {
            val view = compose.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).apply {
                view.draw(Canvas(this))
            }
        }
        val file = File("build/preview/$name.png")
        file.parentFile!!.mkdirs()
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val small = Bitmap.createScaledBitmap(bitmap, 412, 412 * bitmap.height / bitmap.width, true)
        small.writePng(File("build/preview/$name-small.png").outputStream())
    }

    private fun onboard() {
        await("Montar meu plano")
        compose.onNodeWithText("Reading Max").assertIsDisplayed()
        capture("boas-vindas")
        enter("Como quer ser chamado?", "Bruno")
        click("Montar meu plano")
        click("Filosofia")
        click("Continuar")
        enter("Minutos por dia", "0")
        enter("Minutos por dia", "20")
        click("Manhã")
        click("Continuar")
        enter("Livros concluídos", "0")
        click("Usar este plano")
        await("Leitura de hoje")
    }

    @Test fun onboardingPersistsAfterRecreation() {
        onboard()
        val plan = runBlocking { repository.snapshot().plan!! }
        assertEquals("Bruno", plan.name)
        assertEquals(0, plan.previousBooks)
        assertEquals("Filosofia", plan.genres)
        assertEquals(listOf(20, 20, 20, 20, 20, 0, 0), plan.minutes)
        compose.activityRule.scenario.recreate()
        await("Leitura de hoje")
        click("Meu plano")
        await("100 min por semana")
        capture("plano")
        click("Editar plano")
        click("Continuar")
        enter("Livros concluídos", "")
        click("Salvar")
        await("100 min por semana")
        assertEquals(null, runBlocking { repository.snapshot().plan!!.previousBooks })
    }

    @Test fun firstPlanToCompletedBookAndStoryWorksOffline() {
        onboard()
        click("Adicionar livro")
        click("Cadastrar manualmente")
        await("Título")
        enter("Título", "Caderno de estrelas")
        enter("Autor ou autora", "Maria Campos")
        enter("Total de páginas", "120")
        click("Salvar")
        await("Seu progresso")
        icon("Voltar")
        await("Leitura de hoje")
        click("Registrar sessão")
        await("Minutos")
        enter("Minutos", "40")
        enter("Página final", "20")
        click("Salvar sessão")
        await("Lendo · Pág. 20 de 120")
        val afterFirst = runBlocking { repository.snapshot() }
        val projection = requireNotNull(afterFirst.forecast(java.time.LocalDate.now()))
        await("De ${projection.low} a ${projection.high} livros")
        click("Registrar sessão")
        await("Minutos")
        enter("Minutos", "200")
        enter("Página final", "120")
        click("Terminei este livro")
        click("Salvar sessão")
        await("Minha avaliação")
        icon("4 de 5 estrelas")
        enter("O que ficou desta leitura?", "Observação pessoal.")
        click("Salvar avaliação")
        click("Criar Story")
        await("Salvar imagem")
        compose.onNodeWithText("Meu nome").assertIsOff()
        compose.onNodeWithText("Data de conclusão").assertIsOff()
        compose.onNodeWithText("Observação pessoal.").assertDoesNotExist()
        capture("story-previa")
        click("Capa do livro")
        click("Título e autor abaixo da capa")
        await("Escolha a capa ou o título para identificar a leitura.")
        compose.onNodeWithText("Compartilhar").assertIsNotEnabled()
        icon("Voltar")
        await("Minha avaliação")
        icon("Voltar")
        tab("Perfil")
        await("Sessões do período")
        compose.onNodeWithText("Pág. 20 de 120 a Pág. 120 de 120").assertExists()
        val library = runBlocking { repository.snapshot() }
        assertEquals(1, library.readings.size)
        assertEquals(4, library.readings.single().rating)
        assertEquals(120L, library.insights(Period.ALL, java.time.LocalDate.now()).pages)
        assertEquals(14_400L, library.insights(Period.ALL, java.time.LocalDate.now()).time)
        assertEquals(true, library.forecast(java.time.LocalDate.now())?.measured)
        tab("Estante")
        click("Lista")
        await("Concluído · Nota 4 de 5")
    }

    @Test fun catchUpIsAPreviewUntilApprovedAndKeepsThePriorPlan() {
        val today = java.time.LocalDate.now()
        val yesterday = today.minusDays(1)
        val plan = Plan(since = yesterday.toEpochDay(), minutes = List(7) { 30 })
        runBlocking { repository.setPlan(plan) }
        click("Ver ajuste de 30 min no plano")
        click("Ajustar esta semana")
        await("Redistribuir tempo")
        assertEquals(plan, runBlocking { repository.snapshot().plan })
        click("Redistribuir tempo")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().plans.size == 2 } }
        val state = runBlocking { repository.snapshot() }
        assertEquals(plan, state.planOn(yesterday))
        assertEquals(35, state.plan!!.minutesOn(today))
        assertEquals(30, state.plan.minutesOn(today.plusWeeks(1)))
        assertEquals(30, state.plan.catchUp.sum())
        icon("Voltar")
        await("0 de 35 min")
    }

    @Test fun newBookRatingAndRereadKeepThePriorAttempt() {
        seedBooks(0)
        click("Adicionar livro")
        click("Cadastrar manualmente")
        await("Título")
        enter("Título", "Um caminho")
        enter("Autor ou autora", "Ana Lopes")
        enter("Total de páginas", "300")
        click("Salvar")
        click("Concluir leitura")
        tab("Concluir")
        await("Minha avaliação")
        icon("4 de 5 estrelas")
        enter("O que ficou desta leitura?", "Um bom final.")
        click("Salvar avaliação")
        click("Ler de novo")
        await("Iniciar uma releitura?")
        compose.onAllNodesWithText("Ler de novo").onLast().performClick()
        await("Leituras anteriores")
        val library = runBlocking { repository.snapshot() }
        assertEquals(2, library.readings.size)
        assertEquals(4, library.readings.last().rating)
        assertEquals("Um bom final.", library.readings.last().review)
        assertEquals(0, library.current.single().position)
    }

    @Test fun switchShelfModeAndFindByAccentFreeTitle() {
        seedBooks(9)
        tab("Estante")
        await("9 na estante")
        capture("estante")
        click("Lombadas")
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("Lombadas") and (isSelected() or isOn())).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        capture("lombadas")
        click("Lista")
        icon("Buscar na estante")
        enter("Título, autor ou ISBN", "mare")
        await("Tempo de maré")
        compose.onNodeWithText("Tempo de maré").performClick()
        await("Seu progresso")
        capture("livro")
    }

    @Test fun customShelfDesignAndOrderStayAfterRecreation() {
        seedBooks(9)
        tab("Estante")
        icon("Filtros")
        click("Carvalho claro")
        tab("Fechar")
        await("9 na estante")
        capture("carvalho")
        icon("Filtros")
        click("Biblioteca noturna")
        click("Minha ordem")
        tab("Fechar")
        click("Organizar livros")
        await("O vale dos girassóis")
        val first = runBlocking { repository.snapshot().orderedShelf.first().book }
        icon("Mover ${first.title} para baixo")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.positions.isNotEmpty() } }
        click("Lombadas")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.view == ShelfView.SPINES } }
        compose.activityRule.scenario.recreate()
        await("Organizar livros")
        val state = runBlocking { repository.snapshot() }
        assertEquals(first, state.orderedShelf[1].book)
        assertEquals(ShelfTheme.NIGHT, state.shelf.theme)
        assertEquals(ShelfView.SPINES, state.shelf.view)
        capture("noturna")
    }

    @Test fun profileCanSwitchToDarkThemeAndReorderHome() {
        seedBooks()
        tab("Perfil")
        click("Preferências")
        click("Escuro")
        click("Mostrar o livro antes da meta")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().preferences.bookFirst } }
        icon("Voltar")
        tab("Hoje")
        await("Em leitura")
        capture("hoje-escuro")
        assertEquals(Appearance.DARK, runBlocking { repository.snapshot().preferences.appearance })
    }

    @Test fun logEditAndRemoveSessionUpdateTodayAndHistory() {
        seedBooks()
        click("Registrar sessão")
        await("Até onde você chegou?")
        enter("Minutos", "25")
        enter("Página final", "200")
        compose.onNodeWithText("Salvar sessão").assertIsNotEnabled()
        enter("Página final", "20")
        enter("O que você quer lembrar?", "Uma lembrança para revisar.")
        click("Salvar sessão")
        await("Lendo · Pág. 20 de 196")
        capture("hoje")
        tab("Perfil")
        click("Uma lembrança para revisar.")
        await("Editar sessão")
        enter("Página final", "30")
        enter("Minutos", "30")
        click("Salvar sessão")
        await("Pág. 0 de 196 a Pág. 30 de 196")
        click("Uma lembrança para revisar.")
        await("Editar sessão")
        icon("Excluir sessão?")
        tab("Excluir")
        await("Registre uma sessão para ver seu tempo e seus avanços aqui.")
        assertEquals(0, runBlocking { repository.snapshot().next!!.position })
    }

    @Test fun pauseRecreateAndFinishTimerOnlyOnce() {
        seedBooks()
        click("Iniciar leitura")
        await("Pausar")
        enter("O que você quer lembrar?", "Um capítulo importante")
        click("Pausar")
        await("Retomar")
        compose.activityRule.scenario.recreate()
        await("Sessão pausada")
        capture("cronometro")
        click("Retomar")
        await("Pausar")
        click("Encerrar sessão")
        await("Confirmar sessão")
        enter("Minutos", "30")
        enter("Segundos", "0")
        enter("Página final", "196")
        click("Terminei este livro")
        click("Salvar sessão")
        await("Minha avaliação")
        val state = runBlocking { repository.snapshot() }
        assertEquals(null, state.timer)
        assertEquals(1800, state.sessions.single().seconds)
        assertEquals("Um capítulo importante", state.sessions.single().note)
        assertEquals(ReadingStatus.FINISHED, state.readings.single().status)
    }

    @Test fun aBookWithoutArtworkOffersSeparatePhotosWithoutOpeningTheEditor() {
        seedBooks()
        click("O vale dos girassóis")
        await("Seu progresso")
        compose.onNodeWithText("Adicionar capa").performScrollTo().performClick()
        await("Capa e lombada")
        compose.onNodeWithText("Capa").assertExists()
        compose.onNodeWithText("Lombada").assertExists()
        compose.onNodeWithText("Autor ou autora").assertDoesNotExist()
        click("Lombada")
        await("Fotografar")
        icon("Voltar")
        await("Seu progresso")
        assertEquals("O vale dos girassóis", runBlocking { repository.snapshot().next!!.book.title })
    }

    @Test fun suggestionConfirmsWithoutEditingAndCanBeCorrectedFromDetails() {
        seedBooks(0)
        tab("Explorar")
        await("Dom Casmurro")
        tab("Dom Casmurro")
        await("Confira a edição")
        compose.onNodeWithText("Autor ou autora").assertDoesNotExist()
        compose.onNodeWithText("Título").assertDoesNotExist()
        click("Escolher outra edição")
        await("Buscar")
        compose.onNode(hasSetTextAction() and hasText("Título, autor ou ISBN")).assertTextContains("Dom Casmurro")
        icon("Voltar")
        await("Confira a edição")
        enter("Total de páginas", "215")
        click("Adicionar à estante")
        await("Seu progresso")
        val first = runBlocking { repository.snapshot().volumes.single() }
        assertEquals(215, first.book.length)
        assertEquals(ReadingStatus.WISHLIST, first.reading.status)
        assertEquals("Machado de Assis", first.book.author)
        icon("Opções do livro")
        tab("Corrigir dados da edição")
        await("Autor ou autora")
        enter("ISBN", "9788525406798")
        click("Salvar")
        tab("Confirmar alteração")
        await("Seu progresso")
        val changed = runBlocking { repository.snapshot().volumes.single() }
        assertEquals("9788525406798", changed.book.isbn)
        assertEquals(first.reading, changed.reading)
        assertEquals(first.book.id, changed.book.id)
    }

    @Test fun searchAndScannerCanBeCancelledWithoutCreatingBooks() {
        seedBooks(0)
        tab("Explorar")
        await("Para sua próxima leitura")
        capture("explorar")
        tab("Buscar em catálogos")
        await("Escanear livro")
        enter("Título, autor ou ISBN", "9788525406790")
        compose.onNodeWithText("Buscar").assertIsNotEnabled()
        enter("Título, autor ou ISBN", "9788525406798")
        compose.onNodeWithText("Buscar").assertIsEnabled()
        tab("Escanear livro")
        await("Fotografar")
        click("Digitar os dados")
        tab("Cadastrar manualmente")
        await("Título")
        compose.onNode(hasSetTextAction() and hasText("ISBN")).assertTextContains("9788525406798")
        icon("Voltar")
        enter("Título, autor ou ISBN", "Dom Casmurro")
        tab("Cadastrar manualmente")
        await("Título")
        compose.onNode(hasSetTextAction() and hasText("Título")).assertTextContains("Dom Casmurro")
        assertEquals(0, runBlocking { repository.snapshot().books.size })
    }

    @Test fun noteCanBecomeAnEditableCardWithoutLosingItsSource() {
        seedBooks()
        click("O vale dos girassóis")
        click("Caderno")
        click("Nova anotação")
        enter("Páginas", "12")
        enter("Nota", "Uma lembrança do livro.")
        click("Salvar")
        click("Transformar em pergunta")
        await("Resposta")
        compose.onNode(hasSetTextAction() and hasText("Resposta")).assertTextContains("Uma lembrança do livro.")
        click("Como você explicaria esta ideia com suas palavras?")
        enter("Pergunta", "Qual foi a ideia da página 12?")
        click("Salvar")
        await("Revisar agora")
        val entries = runBlocking { repository.snapshot().entries }
        val note = entries.single { it.kind == EntryKind.NOTE }
        val card = entries.single { it.kind == EntryKind.CARD }
        assertEquals("Uma lembrança do livro.", note.body)
        assertEquals(note.body, card.body)
        assertEquals(note.readingId, card.readingId)
        assertEquals(12, card.position)
        assertEquals("Qual foi a ideia da página 12?", card.question)
    }

    @Test fun makeAndReviewACardWithoutExposingTheAnswerFirst() {
        seedBooks()
        click("O vale dos girassóis")
        click("Caderno")
        tab("Criar cartão")
        await("Pergunta")
        enter("Pergunta", "Quem voltou?")
        enter("Resposta", "A vizinha de Clara.")
        click("Salvar")
        await("Revisar agora")
        tab("Revisar agora")
        await("Ver resposta")
        compose.onNodeWithText("A vizinha de Clara.").assertDoesNotExist()
        capture("revisao")
        click("Ver resposta")
        compose.onNodeWithText("A vizinha de Clara.").assertExists()
        click("Lembrei")
        await("Revisões em dia")
        click("Concluir")
        await("Histórico de revisões")
        val state = runBlocking { repository.snapshot() }
        assertEquals(Recall.EASY, state.attempts.single().result)
    }

    @Test
    @Config(sdk = [26], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun oldestSupportedAndroidCanOpenShelfAndRenderLauncher() {
        seedBooks(6)
        tab("Estante")
        await("6 na estante")
        capture("android-8")
        val icon = compose.activity.getDrawable(R.mipmap.ic_launcher)!!
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 512, 512)
        icon.draw(Canvas(bitmap))
        bitmap.writePng(File("build/preview/icone.png").outputStream())
        org.junit.Assert.assertNotEquals(bitmap.getPixel(256, 75), bitmap.getPixel(180, 220))
    }

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun largeFontKeepsActionsAvailableOnASmallPhone() {
        seedBooks()
        RuntimeEnvironment.setFontScale(2f)
        compose.activityRule.scenario.recreate()
        await("Leitura de hoje")
        capture("fonte-grande")
        click("Registrar sessão")
        await("Página final")
        enter("Página final", "12")
        enter("Minutos", "15")
        click("Salvar sessão")
        await("Lendo · Pág. 12 de 196")
        tab("Perfil")
        await("Minhas leituras")
    }

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w600dp-h960dp-xhdpi")
    fun tabletShowsBothShelfAndSearch() {
        seedBooks(9)
        tab("Estante")
        await("9 na estante")
        capture("tablet")
        click("Lombadas")
        icon("Buscar na estante")
        enter("Título, autor ou ISBN", "tempo")
        compose.onNodeWithContentDescription("Tempo de maré", substring = true).performClick()
        await("Seu progresso")
    }
}
