package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import br.com.readingmax.domain.*
import br.com.readingmax.data.BookPhoto
import br.com.readingmax.data.Face
import br.com.readingmax.data.loadArtwork
import br.com.readingmax.ui.StoryOptions
import br.com.readingmax.ui.renderStory
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import br.com.readingmax.ui.writePng
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingMaxTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val repository get() = (compose.activity.application as ReadingApplication).repository

    @org.junit.Before fun keepNetworkOptIn() {
        compose.runOnIdle {
            androidx.lifecycle.ViewModelProvider(compose.activity)[LibraryViewModel::class.java].artwork.pause()
        }
    }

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

    private fun awaitCovers(photos: Int, missing: Int = 0) {
        val available = compose.onAllNodes(hasStateDescription("Capa · Minha foto"), useUnmergedTree = true)
        val unconfirmed = compose.onAllNodes(hasStateDescription("Sem capa confirmada"), useUnmergedTree = true)
        compose.waitUntil(6000) {
            available.fetchSemanticsNodes().size == photos && unconfirmed.fetchSemanticsNodes().size == missing
        }
        compose.waitForIdle()
    }

    private fun awaitShelfImages(count: Int) {
        val loaded = hasStateDescription("Capa · Minha foto") or hasStateDescription("Sem capa confirmada") or
            hasStateDescription("Lombada provisória") or hasStateDescription("Lombada da edição")
        compose.waitUntil(6000) { compose.onAllNodes(loaded, useUnmergedTree = true).fetchSemanticsNodes().size == count }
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

    private fun chooseView(view: String) {
        icon("Organizar estante")
        click(view)
        tab("Fechar")
        compose.waitUntil(5000) { compose.onAllNodes(hasText(view) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun narrowSpinesOfferAllTitlesAndKeepAnIndividualChoiceAfterRotation() {
        seedBooks(9)
        tab("Estante")
        chooseView("Mista")
        icon("Organizar estante")
        click("Agrupar por leitura")
        tab("Fechar")
        await("Lendo")
        capture("mista-360")
        compose.onAllNodesWithContentDescription("Escolher livro na prateleira", substring = true)
            .onFirst().performClick()
        val book = runBlocking { repository.snapshot().orderedShelf[1].book }
        icon("Posição de ${book.title}")
        click("Destacar capa")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.facing[book.id] == Facing.COVER } }
        RuntimeEnvironment.setFontScale(1.65f)
        compose.activityRule.scenario.recreate()
        await("Lendo")
        chooseView("Lista")
        icon("Posição de ${book.title}")
        click("Exibir lombada")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.facing[book.id] == Facing.SPINE } }
        val state = runBlocking { repository.snapshot() }
        assertEquals(ShelfView.MIXED, state.shelf.view)
        assertEquals(true, state.shelf.groupByReading)
        assertEquals(9, state.books.size)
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

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun widgetPrivacyOpensSettingsWithoutRevealingABookOrChangingThePreference() {
        seedBooks()
        RuntimeEnvironment.setFontScale(1.6f)
        compose.activityRule.scenario.recreate()
        await("Leitura de hoje")
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        compose.runOnIdle { model.setWidgetPrivacy(true) }
        val id = runBlocking { repository.snapshot().books.first().id }
        compose.runOnIdle {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(compose.activity, Intent().putExtra(br.com.readingmax.widget.WIDGET_TARGET, id))
        }
        await("Ocultar títulos e capas nos widgets")
        compose.onNodeWithText("Ocultar títulos e capas nos widgets").assertIsDisplayed().assertIsOn()
        compose.onNodeWithText("Seu progresso").assertDoesNotExist()
        click("Ocultar títulos e capas nos widgets")
        compose.activityRule.scenario.recreate()
        await("Ocultar títulos e capas nos widgets")
        compose.onNodeWithText("Ocultar títulos e capas nos widgets").assertIsOff()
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

    @Test fun showsMissingFacesForAnExistingCopyAndCanIdentifyItInPlace() {
        seedBooks()
        tab("Estante")
        icon("Organizar estante")
        click("Completar imagens da estante")
        await("Sem capa · 1")
        await("Sem lombada · 1")
        await("Com as duas · 0")
        click("Confirmar edição")
        click("Encontrar edição")
        await("Título, autor ou ISBN")
        compose.onNode(hasSetTextAction() and hasText("Título, autor ou ISBN")).assertTextContains("O vale dos girassóis")
        enter("Título, autor ou ISBN", "978-65-6005-016-7")
        click("Buscar")
        await("O Sobrinho do Mago")
        val id = runBlocking { repository.snapshot().books.single().id }
        click("É esta edição")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().books.single().isbn == "9786560050167" } }
        assertEquals(id, runBlocking { repository.snapshot().books.single().id })
        assertEquals(ReadingStatus.READING, runBlocking { repository.snapshot().volumes.single().reading.status })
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
        await("100 min por semana")
        click("Continuar")
        enter("Livros concluídos", "0")
        click("Revisar plano")
        await("Leitura pela manhã")
        await("5 dias de leitura · 2 de descanso")
        await("20 min por dia de leitura")
        await("Últimos 12 meses · 0 livros")
        compose.onNodeWithText("Registrar primeira sessão").assertDoesNotExist()
        capture("resumo")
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
        click("Revisar plano")
        await("Últimos 12 meses · Não informado")
        click("Salvar")
        await("100 min por semana")
        assertEquals(null, runBlocking { repository.snapshot().plan!!.previousBooks })
    }

    @Test fun firstBookCanBeChosenFromThePlanBeforeCalibrationThenMeasured() {
        click("Montar meu plano")
        click("Fantasia")
        click("Continuar")
        enter("Minutos por dia", "30")
        click("Sáb")
        await("180 min por semana")
        capture("rotina")
        val monday = compose.onNodeWithText("Seg").getUnclippedBoundsInRoot()
        val sunday = compose.onNodeWithText("Dom").getUnclippedBoundsInRoot()
        assertEquals(monday.top, sunday.top)
        compose.onNodeWithText("Seg").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        click("Continuar")
        enter("Livros concluídos", "4")
        click("Revisar plano")
        await("Leitura noturna")
        await("6 dias de leitura · 1 de descanso")
        await("Últimos 12 meses · 4 livros")
        click("Escolher primeiro livro")
        await("Escanear livro")
        tab("Escanear livro")
        await("Fotografar")
        icon("Voltar")
        enter("Título, autor ou ISBN", "O Hobbit")
        tab("Cadastrar manualmente")
        enter("Autor ou autora", "J.R.R. Tolkien")
        enter("Total de páginas", "336")
        click("Salvar")
        await("O Hobbit")
        compose.activityRule.scenario.recreate()
        await("O Hobbit")
        await("180 min por semana")
        await("Últimos 12 meses · 4 livros")
        assertEquals(null, runBlocking { repository.snapshot().plan })
        compose.onAllNodesWithText("Confiança", substring = true).assertCountEquals(0)
        click("Usar este plano")
        await("Leitura de hoje")
        val state = runBlocking { repository.snapshot() }
        assertEquals(state.books.single().id, state.plan!!.preferredBook)
        assertEquals("Fantasia", state.plan!!.genres)
        assertEquals(null, state.forecast(java.time.LocalDate.now()))
        runBlocking { repository.setPhoto(state.books.single(), Face.FRONT, sampleCover("hobbit-print.jpg", 1)) }
        click("Meu plano")
        click("Registrar primeira sessão")
        enter("Minutos", "20")
        enter("Página final", "10")
        click("Salvar sessão")
        await("Cerca de 15 páginas por dia de leitura")
        val measured = runBlocking { repository.snapshot() }.forecast(java.time.LocalDate.now())!!
        await("De ${measured.low} a ${measured.high} livros")
        compose.onNodeWithText("Confiança inicial", substring = true).assertExists()
        awaitCovers(photos = 1)
        capture("plano-medido")
        click("Editar plano")
        enter("Minutos por dia", "40")
        click("Continuar")
        click("Revisar plano")
        await("Cerca de 20 páginas por dia de leitura")
        await("240 min por semana")
        val beforeSave = runBlocking { repository.snapshot() }
        assertEquals(180, beforeSave.plan!!.minutes.sum())
        val draft = beforeSave.plan!!.copy(minutes = listOf(40, 40, 40, 40, 40, 40, 0))
        val estimate = beforeSave.copy(plans = listOf(draft) + beforeSave.plans).forecast(java.time.LocalDate.now())!!
        await("De ${estimate.low} a ${estimate.high} livros")
        click("Salvar")
        await("240 min por semana")
        assertEquals(estimate, runBlocking { repository.snapshot() }.forecast(java.time.LocalDate.now()))
    }

    @Test @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun aPausedRoutineAndLargeTypeKeepRestDaysAndNoInventedForecast() {
        click("Montar meu plano")
        click("Continuar")
        enter("Minutos por dia", "0")
        click("Tarde")
        await("7 dias de descanso")
        click("Continuar")
        click("Revisar plano")
        await("Leitura à tarde")
        RuntimeEnvironment.setFontScale(2f)
        compose.activityRule.scenario.recreate()
        await("0 min por semana")
        capture("resumo-ampliado")
        val brand = compose.onNodeWithText("Reading Max").getUnclippedBoundsInRoot()
        val stage = compose.onNodeWithText("Etapa 5 de 5").getUnclippedBoundsInRoot()
        org.junit.Assert.assertTrue(brand.right + 8.dp <= stage.left || brand.bottom <= stage.top)
        compose.onNodeWithText("Dom · Dia livre", substring = true).assertExists()
        compose.onNodeWithText("De 0 a 0 livros").assertDoesNotExist()
        click("Usar este plano")
        await("Leitura de hoje")
        val plan = runBlocking { repository.snapshot().plan!! }
        assertEquals(Shift.AFTERNOON, plan.shift)
        assertEquals(List(7) { 0 }, plan.minutes)
        assertEquals(null, plan.previousBooks)
    }

    @Test fun aDifferentTimeForEachDaySurvivesReviewAndCancelledChanges() {
        val routine = Plan(minutes = listOf(10, 0, 30, 0, 30, 10, 0))
        runBlocking { repository.setPlan(routine) }
        click("Meu plano")
        await("80 min por semana")
        click("Editar plano")
        enter("seg.", "20")
        await("90 min por semana")
        click("Continuar")
        click("Revisar plano")
        await("De 10 a 30 min por dia de leitura")
        await("4 dias de leitura · 3 de descanso")
        await("Qua, Sex · 30 min")
        capture("resumo-variado")
        click("Cancelar")
        await("80 min por semana")
        assertEquals(routine, runBlocking { repository.snapshot().plan })
    }

    @Test fun firstPlanCanOpenTheLogDirectlyButOnlySavingTheSessionCounts() {
        val book = Book(title = "O caminho", length = 200)
        val reading = Reading(bookId = book.id, status = ReadingStatus.READING)
        runBlocking { repository.saveBook(book, reading) }
        click("Montar meu plano")
        click("Filosofia")
        click("Continuar")
        click("Continuar")
        click("Revisar plano")
        await(book.title)
        assertEquals(null, runBlocking { repository.snapshot().plan })
        compose.onNodeWithText("Registrar primeira sessão").performScrollTo().performClick()
        await("Salvar sessão")
        await(book.title)
        compose.activityRule.scenario.recreate()
        await("Salvar sessão")
        val state = runBlocking { repository.snapshot() }
        assertEquals(1, state.plans.size)
        assertEquals(0, state.sessions.size)
        enter("Minutos", "20")
        enter("Página final", "8")
        click("Salvar sessão")
        await("Leitura de hoje")
        val logged = runBlocking { repository.snapshot() }.sessions.single()
        assertEquals(reading.id, logged.readingId)
        assertEquals(8, logged.delta)
        click("Meu plano")
        compose.onNodeWithText("Registrar primeira sessão").assertDoesNotExist()
    }

    @Test fun aStalePaceCanBeMeasuredFromEitherPlanScreenAndCancelledWithoutLogging() {
        seedBooks()
        val old = runBlocking {
            val reading = repository.snapshot().next!!.reading
            val log = Session(readingId = reading.id, day = java.time.LocalDate.now().minusDays(31).toEpochDay(),
                start = 0, end = 12, seconds = 1200)
            repository.saveSession(log, finish = false)
            log
        }
        click("Meu plano")
        await("Editar plano")
        compose.onNodeWithText("Registrar primeira sessão").assertDoesNotExist()
        compose.onNodeWithText("Registrar sessão").assertExists()
        click("Editar plano")
        enter("Minutos por dia", "35")
        click("Continuar")
        click("Revisar plano")
        click("Registrar sessão")
        await("Salvar sessão")
        icon("Voltar")
        await("35 min por dia de leitura")
        val state = runBlocking { repository.snapshot() }
        assertEquals(listOf(old), state.sessions)
        assertEquals(2, state.plans.size)
    }

    @Test fun aRunningTimerDoesNotOfferASecondLogInThePlan() {
        seedBooks()
        val app = compose.activity.application as ReadingApplication
        runBlocking { repository.startTimer(repository.snapshot().next!!.reading.id, app.sample()) }
        click("Meu plano")
        await("Editar plano")
        compose.onNodeWithText("Registrar primeira sessão").assertDoesNotExist()
        click("Editar plano")
        click("Continuar")
        click("Revisar plano")
        await("O vale dos girassóis")
        compose.onNodeWithText("Registrar primeira sessão").assertDoesNotExist()
        compose.onNodeWithText("Registrar sessão").assertDoesNotExist()
        assertEquals(true, runBlocking { repository.snapshot().timer!!.running })
    }

    @Test fun rereadFromThePlanLogsAgainstTheNewAttempt() {
        seedBooks()
        val book = Book(title = "Luz do dia", length = 96)
        val previous = Reading(bookId = book.id, status = ReadingStatus.FINISHED, rating = 5)
        runBlocking { repository.saveBook(book, previous) }
        click("Meu plano")
        click("Editar plano")
        click("Continuar")
        click("Revisar plano")
        click("Trocar livro")
        tab(book.title)
        await("Ao salvar, você começará uma releitura. As sessões e a avaliação anteriores ficam no histórico.")
        compose.onNodeWithText("Registrar primeira sessão").performScrollTo().performClick()
        await("Salvar sessão")
        await(book.title)
        enter("Minutos", "30")
        enter("Página final", "15")
        click("Salvar sessão")
        await("Cerca de 15 páginas por dia de leitura")
        val state = runBlocking { repository.snapshot() }
        assertEquals(5, state.byReading.getValue(previous.id).rating)
        assertEquals(book.id, state.next!!.book.id)
        assertEquals(false, state.next!!.reading.id == previous.id)
        assertEquals(state.next!!.reading.id, state.sessions.single().readingId)
    }

    @Test fun shelfChoiceOnlyChangesTheReadingStatusWhenThePlanIsConfirmed() {
        seedBooks()
        val book = Book(title = "Dom Casmurro", length = 226, author = "Machado de Assis")
        runBlocking {
            repository.saveBook(book, Reading(bookId = book.id, status = ReadingStatus.WISHLIST),
                BookPhoto(Face.FRONT, sampleCover("cover-fixture.jpg")))
        }
        click("Meu plano")
        click("Editar plano")
        click("Continuar")
        click("Revisar plano")
        click("Trocar livro")
        await("Dom Casmurro")
        tab("Dom Casmurro")
        await("Dom Casmurro")
        await("Ao salvar, este livro passará para Lendo.")
        compose.activityRule.scenario.recreate()
        await("Dom Casmurro")
        awaitCovers(photos = 1)
        capture("resumo-livro")
        compose.onNodeWithText("Abrir o registro também salva o plano.").performScrollTo()
        capture("resumo-registro")
        val old = runBlocking { repository.snapshot() }
        assertEquals(null, old.plan!!.preferredBook)
        assertEquals(ReadingStatus.WISHLIST, old.volumes.single { it.book.id == book.id }.reading.status)
        click("Salvar")
        await("Registrar primeira sessão")
        val current = runBlocking { repository.snapshot() }
        assertEquals(book.id, current.next!!.book.id)
        assertEquals(ReadingStatus.READING, current.next!!.reading.status)
        assertEquals(2, current.readings.size)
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
        compose.onNodeWithText("Frase de abertura").assertIsOff()
        compose.onNodeWithText("Capa do livro").assertDoesNotExist()
        capture("story-previa")
        click("Frase de abertura")
        await("Salvar imagem")
        compose.onNodeWithText("Frase de abertura").assertIsOn()
        click("Adicionar capa")
        await("Capa e lombada")
        icon("Voltar")
        await("Salvar imagem")
        compose.onNodeWithText("Frase de abertura").assertIsOn()
        click("Título e autor")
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
        chooseView("Lista")
        await("Concluído · Nota 4 de 5")
    }

    @Test fun storyPickerReturnsTheSamePreviewAfterRecreation() {
        seedBooks(0)
        val book = Book(title = "O Leão, a Feiticeira e o Guarda-roupa", author = "C. S. Lewis", length = 208)
        val reading = Reading(bookId = book.id, status = ReadingStatus.FINISHED, rating = 5, review = "Privado")
        val saved = runBlocking {
            repository.saveBook(book, reading, BookPhoto(Face.FRONT, sampleCover("narnia-publisher.jpg")))
            sampleSpine()?.let { repository.setPhoto(repository.snapshot().books.single(), Face.SPINE, it) }
            repository.snapshot().books.single()
        }
        tab("Estante")
        await("1 na estante")
        compose.onNodeWithContentDescription("O Leão", substring = true).performClick()
        click("Criar Story")
        await("Salvar imagem")
        compose.onNodeWithText("Capa do livro").assertIsOn()
        compose.onNodeWithText("Frase de abertura").assertIsOff()
        capture("story-foto")
        compose.onNodeWithContentDescription("Prévia da imagem para Stories").performClick()
        await("Fechar prévia")
        tab("Fechar prévia")
        click("Frase de abertura")
        click("Editorial")
        await("Salvar imagem")
        click("Salvar imagem")
        val activity = shadowOf(compose.activity)
        compose.waitUntil(10_000) { activity.peekNextStartedActivityForResult() != null }
        val picker = activity.nextStartedActivityForResult
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.intent.action)
        assertEquals("image/png", picker.intent.type)
        compose.activityRule.scenario.recreate()
        await("Criar Story")
        val target = File(compose.activity.cacheDir, "story-test.png")
        val result = Intent().setData(Uri.fromFile(target))
        compose.runOnIdle {
            compose.activity.activityResultRegistry.dispatchResult(picker.requestCode, Activity.RESULT_OK, result)
        }
        await("Imagem salva.")
        val art = runBlocking { compose.activity.loadArtwork(saved, 1536) }
        val expected = compose.activity.renderStory(saved, art.front,
            StoryOptions(false, true, true, 5, "", "", opening = true), art.spine)
        assertEquals(true, expected.sameAs(BitmapFactory.decodeFile(target.path)))
        compose.onNodeWithText("Privado").assertDoesNotExist()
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

    @Test fun shelfAndDetailUseTheSamePhotoAndLetTheReaderInspectTheFront() {
        seedBooks(0)
        val examples = listOf(
            Triple("O Leão, a Feiticeira e o Guarda-roupa", "C. S. Lewis", "narnia-publisher.jpg"),
            Triple("O Hobbit", "J.R.R. Tolkien", "hobbit-print.jpg"),
            Triple("Dom Casmurro", "Machado de Assis", "cover-fixture.jpg"),
            Triple("O Hobbit", "J.R.R. Tolkien", "hobbit-cover.jpg"),
        )
        runBlocking {
            for (i in 8 downTo 0) {
                val (title, author, file) = examples[i % 4]
                val book = Book(title = title, author = author, length = listOf(208, 336, 256, 320)[i % 4])
                val image = sampleCover(file, i)
                repository.saveBook(book, Reading(bookId = book.id, status = ReadingStatus.READING),
                    BookPhoto(Face.FRONT, image))
                if (i % 4 == 0) sampleSpine()?.let {
                    repository.setPhoto(repository.snapshot().byBook.getValue(book.id), Face.SPINE, it)
                }
            }
        }
        tab("Estante")
        await("9 na estante")
        awaitCovers(photos = 9)
        capture("estante-fotos")
        compose.onAllNodesWithContentDescription("O Leão", substring = true).onFirst().performClick()
        await("Capa · Minha foto")
        capture("livro-3d")
        icon("Ver capa de frente")
        compose.onNodeWithContentDescription("Ver em 3D").assertExists()
        capture("livro-frente")
        icon("Voltar")
        fun selectView(view: String) {
            chooseView(view)
            awaitShelfImages(9)
        }
        selectView("Mista")
        assertEquals(ShelfView.MIXED, runBlocking { repository.snapshot().shelf.view })
        capture("estante-mista")
        selectView("Lombadas")
        compose.onAllNodes(hasStateDescription("Lombada provisória"), useUnmergedTree = true)
            .onFirst().assertExists()
        capture("estante-lombadas")
        // Repartition the rows repeatedly. Every visible book must leave its loading state.
        repeat(3) {
            selectView("Capas")
            selectView("Mista")
            selectView("Lombadas")
        }
        chooseView("Lista")
        await("Dom Casmurro")
        assertEquals(9, runBlocking { repository.snapshot().books.size })
    }

    @Test fun historicalCoversReachBothShelfThemesTheBookAndTheExportedStory() {
        val editions = publicEditions()
        val first = editions.first().book
        val today = java.time.LocalDate.now().toEpochDay()
        val reading = Reading(bookId = first.id, status = ReadingStatus.READING)
        runBlocking {
            for (edition in editions) {
                val attempt = if (edition.book == first) reading
                    else Reading(bookId = edition.book.id, status = ReadingStatus.WISHLIST)
                repository.saveBook(edition.book, attempt, edition.photo())
            }
            repository.saveSession(Session(readingId = reading.id, day = today, start = 0, end = 9, seconds = 900), false)
            repository.updatePreferences {
                copy(appearance = Appearance.LIGHT, shelf = ShelfSettings(order = ShelfOrder.ADDED, theme = ShelfTheme.OAK))
            }
            repository.setPlan(Plan(minutes = List(7) { 30 }, previousBooks = 6))
        }
        await(first.title)
        click(first.title)
        await("Capa · Minha foto")
        capture("guia-livro")
        icon("Voltar")
        await("Leitura de hoje")
        awaitCovers(photos = 1)
        capture("guia-hoje")
        tab("Estante")
        await("6 na estante")
        awaitCovers(photos = 5, missing = 1)
        capture("guia-estante")
        chooseView("Mista")
        awaitShelfImages(6)
        capture("guia-mista")
        runBlocking {
            repository.updatePreferences {
                copy(appearance = Appearance.DARK, shelf = shelf!!.copy(theme = ShelfTheme.NIGHT, view = ShelfView.COVERS))
            }
        }
        compose.waitUntil(5000) { compose.onAllNodes(hasText("Capas") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        awaitCovers(photos = 5, missing = 1)
        capture("guia-noturna")
        compose.onNodeWithContentDescription(first.title, substring = true).performClick()
        await("Capa · Minha foto")
        capture("guia-livro-noturno")
        runBlocking {
            repository.saveSession(Session(readingId = reading.id, day = today, start = 9, end = 143, seconds = 9600), true)
            repository.rate(reading.id, 5, "Comentário privado")
            repository.updatePreferences { copy(appearance = Appearance.LIGHT) }
        }
        click("Criar Story")
        await("Salvar imagem")
        compose.onNodeWithText("Frase de abertura").assertIsOff()
        compose.onNodeWithText("Comentário privado").assertDoesNotExist()
        capture("guia-story-previa")
        click("Salvar imagem")
        val activity = shadowOf(compose.activity)
        compose.waitUntil(5000) { activity.peekNextStartedActivityForResult() != null }
        val picker = activity.nextStartedActivityForResult
        val target = File("build/preview/guia-story.png").absoluteFile
        compose.runOnIdle {
            compose.activity.activityResultRegistry.dispatchResult(
                picker.requestCode, Activity.RESULT_OK, Intent().setData(Uri.fromFile(target)))
        }
        await("Imagem salva.")
        val exported = BitmapFactory.decodeFile(target.path)
        val book = runBlocking { repository.snapshot().byBook.getValue(first.id) }
        val art = runBlocking { compose.activity.loadArtwork(book, 1536, offline = true) }
        val expected = compose.activity.renderStory(book, art.front, StoryOptions(true, true, true, 5, "", ""))
        assertEquals(true, exported.sameAs(expected))
    }

    @Test fun aLargeLibraryCanScrollToAnotherBookAndOpenItFromTheAccessibleList() {
        val books = (1..132).map { i -> Book(title = "Volume $i", addedAt = i.toLong()) }
        val readings = books.mapIndexed { i, book ->
            Reading(bookId = book.id, status = ReadingStatus.READING, startedAt = i.toLong())
        }
        runBlocking {
            repository.restore(br.com.readingmax.data.Backup(1, listOf(Plan()), Preferences(),
                books, readings, emptyList(), emptyList(), emptyList()), emptyShelf = true)
            val large = Bitmap.createBitmap(1536, 2048, Bitmap.Config.ARGB_8888)
            (books.take(7) + books.takeLast(7)).forEach { repository.setPhoto(it, Face.FRONT, large) }
            large.recycle()
        }
        tab("Estante")
        await("132 na estante")
        // The count is available before the JPEG header pass finishes.
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription("Volume 132,", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasContentDescription("Volume 1,", substring = true))
        compose.onNodeWithContentDescription("Volume 1,", substring = true).assertExists()
        list.performScrollToIndex(0)
        chooseView("Lombadas")
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("Lombadas") and isSelected()).fetchSemanticsNodes().isNotEmpty()
        }
        list.performScrollToNode(hasContentDescription("Volume 1,", substring = true))
        list.performScrollToIndex(0)
        chooseView("Lista")
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("Lista") and (isSelected() or isOn())).fetchSemanticsNodes().isNotEmpty()
        }
        list.performScrollToNode(hasText("Volume 1"))
        tab("Volume 1")
        await("Seu progresso")
        await("Capa · Minha foto")
        compose.onNodeWithText("Volume 1").assertExists()
    }

    @Test fun switchShelfModeAndFindByAccentFreeTitle() {
        seedBooks(9)
        tab("Estante")
        await("9 na estante")
        capture("estante")
        chooseView("Lombadas")
        compose.waitUntil(5000) {
            compose.onAllNodes(hasText("Lombadas") and (isSelected() or isOn())).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        capture("lombadas")
        chooseView("Lista")
        icon("Buscar na estante")
        enter("Título, autor ou ISBN", "mare")
        await("Tempo de maré")
        compose.onNodeWithText("Tempo de maré").performClick()
        await("Seu progresso")
        capture("livro")
    }

    private fun personalize() {
        icon("Organizar estante")
        click("Personalizar")
        await("Fundos")
    }

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun shelfStudioPreviewsMovesAndCancelsChangesToTheWholeScene() {
        seedBooks(9)
        tab("Estante")
        chooseView("Mista")
        personalize()
        click("Verde de estudo")
        tab("Madeira")
        click("Mogno")
        tab("Objetos")
        click("Planta")
        icon("Mover à direita")
        icon("Girar objeto")
        icon("Aumentar objeto")
        compose.activityRule.scenario.recreate()
        await("Objetos")
        capture("editor-360")
        tab("Salvar")
        await("9 na estante")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.scene.objects.isNotEmpty() } }
        val saved = runBlocking { repository.snapshot().shelf }
        assertEquals(ShelfWall.STUDY, saved.wall)
        assertEquals(ShelfTheme.NIGHT, saved.theme)
        val plant = saved.scene.objects.single()
        assertEquals(2, plant.scale)
        assertEquals(2, plant.angle)
        assertEquals(ShelfObject.PLANT, plant.model)
        icon("Editar planta")
        icon("Remover objeto")
        click("Relógio")
        tab("Cancelar")
        await("9 na estante")
        assertEquals(saved, runBlocking { repository.snapshot().shelf })
        icon("Editar planta")
        icon("Remover objeto")
        tab("Salvar")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.scene.objects.isEmpty() } }
    }

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun shelfStudioRespectsExplicitWoodAndLargeText() {
        seedBooks(9)
        RuntimeEnvironment.setFontScale(2f)
        compose.activityRule.scenario.recreate()
        tab("Estante")
        personalize()
        tab("Madeira")
        click("Mogno")
        tab("Fundos")
        click("Reboco claro")
        capture("cena-ampliada")
        tab("Objetos")
        click("Relógio")
        icon("Mover à esquerda")
        icon("Diminuir objeto")
        tab("Salvar")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.scene.objects.isNotEmpty() } }
        val saved = runBlocking { repository.snapshot().shelf }
        assertEquals(0, saved.scene.objects.single().scale)
        assertEquals(ShelfTheme.NIGHT, saved.theme)
        assertEquals(ShelfWall.PLASTER, saved.wall)
    }

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w360dp-h740dp-xhdpi")
    fun shelfStudioShowsThePhysicalBooksAndBothPropsOfflineOnPhone() = showcaseScene("360")

    @Test
    @Config(sdk = [35], qualifiers = "pt-rBR-w600dp-h900dp-xhdpi")
    fun shelfStudioShowsThePhysicalBooksAndBothPropsOfflineOnTablet() = showcaseScene("600")

    private fun showcaseScene(size: String) {
        val editions = publicEditions()
        runBlocking {
            for (edition in editions) repository.saveBook(edition.book,
                Reading(bookId = edition.book.id, status = ReadingStatus.READING), edition.photo())
            repository.setPlan(Plan())
            val volumes = repository.snapshot().orderedShelf
            val objects = listOf(
                ShelfDecoration(kind = "PLANT", anchor = volumes[1].book.id),
                ShelfDecoration(kind = "CLOCK", anchor = volumes[3].book.id, angle = 0),
            )
            repository.updatePreferences {
                val faces = volumes.associate { it.book.id to if (it == volumes[4]) Facing.SPINE else Facing.COVER }
                copy(shelf = ShelfSettings(theme = ShelfTheme.OAK, scene = ShelfScene("PLASTER", objects),
                    view = if (size == "360") ShelfView.MIXED else ShelfView.COVERS, facing = faces))
            }
        }
        await("Leitura de hoje")
        tab("Estante")
        await("6 na estante")
        for (wall in listOf("PLASTER", "LINEN", "WOOD", "STUDY")) {
            runBlocking {
                repository.updatePreferences {
                    val saved = checkNotNull(shelf)
                    copy(shelf = saved.copy(scene = saved.scene.copy(wall = wall)))
                }
            }
            compose.waitUntil(8000) { compose.onAllNodesWithContentDescription("Editar relógio").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(8000) {
                compose.onAllNodes(hasTestTag("wall-$wall"), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            awaitShelfImages(6)
            capture("cena-$wall-$size")
        }
        personalize()
        compose.waitUntil(6000) {
            compose.onAllNodes(hasTestTag("wall-WOOD"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        capture("fundos-$size")
        tab("Cancelar")
    }

    @Test fun customShelfDesignAndOrderStayAfterRecreation() {
        seedBooks(9)
        tab("Estante")
        personalize()
        click("Carvalho claro")
        tab("Salvar")
        await("9 na estante")
        capture("carvalho")
        personalize()
        click("Biblioteca noturna")
        tab("Salvar")
        icon("Organizar estante")
        click("Minha ordem")
        tab("Fechar")
        click("Organizar livros")
        await("O vale dos girassóis")
        val first = runBlocking { repository.snapshot().orderedShelf.first().book }
        icon("Mover ${first.title} para baixo")
        compose.waitUntil(5000) { runBlocking { repository.snapshot().shelf.positions.isNotEmpty() } }
        chooseView("Lombadas")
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

    @Test fun filteredQueueSkipsResumesAndApprovesOnlyTheSelectedMissingFace() {
        seedBooks(3)
        val books = runBlocking { repository.snapshot().books }
        runBlocking { repository.setPhoto(books.last(), Face.SPINE,
            Bitmap.createBitmap(60, 400, Bitmap.Config.ARGB_8888)) }
        tab("Estante")
        icon("Organizar estante")
        click("Completar imagens da estante")
        await("Sem capa · 3")
        await("Sem lombada · 2")
        click("Sem lombada")
        click("Completar em sequência")
        await("Lombada · 1 de 2")
        await(books.first().title)
        click("Pular esta foto")
        await(books[1].title)
        icon("Voltar")
        click("Completar em sequência")
        await(books[1].title)
        val uri = Uri.parse("content://example.test/album/spine-02")
        val stream = java.io.ByteArrayOutputStream()
        Bitmap.createBitmap(50, 540, Bitmap.Config.ARGB_8888).writePng(stream)
        shadowOf(compose.activity.contentResolver).registerInputStreamSupplier(uri) { stream.toByteArray().inputStream() }
        click("Escolher uma foto")
        val picker = shadowOf(compose.activity).nextStartedActivityForResult
        compose.runOnIdle {
            compose.activity.activityResultRegistry.dispatchResult(picker.requestCode, Activity.RESULT_OK, Intent().setData(uri))
        }
        click("Conferir recorte")
        click("Usar esta foto")
        await("Sem lombada · 1")
        await("Sem capa · 3")
        val library = runBlocking { repository.snapshot() }
        assertEquals(3, library.books.size)
        assertEquals(null, library.byBook[books.first().id]!!.spinePhoto)
        assertEquals(null, library.byBook[books[1].id]!!.frontPhoto)
        requireNotNull(library.byBook[books[1].id]!!.spinePhoto)
    }

    @Test fun photoPickerAndSpinePreviewSurviveRotationUntilThePhotoIsApproved() {
        seedBooks()
        click("O vale dos girassóis")
        click("Adicionar capa")
        click("Lombada")
        val uri = Uri.parse("content://example.test/album/spine")
        val stream = java.io.ByteArrayOutputStream()
        Bitmap.createBitmap(512, 74, Bitmap.Config.ARGB_8888).writePng(stream)
        shadowOf(compose.activity.contentResolver).registerInputStreamSupplier(uri) {
            stream.toByteArray().inputStream()
        }
        click("Escolher uma foto")
        val picker = shadowOf(compose.activity).nextStartedActivityForResult
        compose.activityRule.scenario.recreate()
        compose.runOnIdle {
            compose.activity.activityResultRegistry.dispatchResult(picker.requestCode, Activity.RESULT_OK, Intent().setData(uri))
        }
        click("Girar 90°")
        click("Ajuste fino")
        compose.activityRule.scenario.recreate()
        await("Superior esquerdo")
        await("Posição horizontal")
        click("Conferir recorte")
        compose.activityRule.scenario.recreate()
        assertEquals(null, runBlocking { repository.snapshot().books.single().spinePhoto })
        click("Usar esta foto")
        await("Capa e lombada")
        val saved = runBlocking { repository.snapshot().books.single() }
        assertEquals(null, saved.frontPhoto)
        val spine = requireNotNull(runBlocking { compose.activity.loadArtwork(saved, 1024) }.spine)
        assertEquals(74, spine.width)
        assertEquals(512, spine.height)
        compose.onNodeWithText("Lombada").assertIsSelected()
        await("Remover minha foto")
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
        awaitCovers(photos = 0, missing = 1)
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
        compose.onNodeWithText("Capas").assertIsDisplayed()
        chooseView("Lista")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("O vale dos girassóis"))
        compose.onNodeWithText("O vale dos girassóis").assertIsDisplayed()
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
        chooseView("Mista")
        capture("mista-tablet")
        chooseView("Lombadas")
        icon("Buscar na estante")
        enter("Título, autor ou ISBN", "tempo")
        compose.onNodeWithContentDescription("Tempo de maré", substring = true).performClick()
        await("Seu progresso")
    }
}
