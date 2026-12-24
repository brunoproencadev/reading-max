package br.com.readingmax

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR-w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingMaxTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val repository get() = (compose.activity.application as ReadingApplication).repository

    private fun await(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun click(text: String) {
        await(text)
        compose.onNodeWithText(text).performScrollTo().performClick()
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
}
