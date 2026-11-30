package com.inisialkey.fieldmonitoring.report.ui.form

import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.inisialkey.fieldmonitoring.core.ui.labelRes
import com.inisialkey.fieldmonitoring.report.domain.Category
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class CategorySectionTest {

    @get:Rule
    val compose = createComposeRule()

    private fun label(category: Category) = RuntimeEnvironment.getApplication().getString(category.labelRes())

    private val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    @Test
    fun `exposes every category as a radio button`() {
        compose.setContent { CategorySection(selected = null, error = null, onSelect = {}) }

        compose.onAllNodes(radioButton).assertCountEquals(Category.entries.size)
        Category.entries.forEach { category -> compose.onNode(radioButton and hasText(label(category))).assertExists() }
    }

    @Test
    fun `marks only the chosen category as selected`() {
        compose.setContent { CategorySection(selected = Category.MANGROVE, error = null, onSelect = {}) }

        Category.entries.forEach { category ->
            val chip = compose.onNode(radioButton and hasText(label(category)))
            if (category == Category.MANGROVE) chip.assertIsSelected() else chip.assertIsNotSelected()
        }
    }

    @Test
    fun `reports the tapped category`() {
        var chosen: Category? = null
        compose.setContent { CategorySection(selected = null, error = null, onSelect = { chosen = it }) }

        compose.onNodeWithText(label(Category.MANGROVE)).performClick()

        assertEquals(Category.MANGROVE, chosen)
    }
}
