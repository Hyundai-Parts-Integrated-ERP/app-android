package com.allright.app.feature.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.allright.app.core.designsystem.theme.AllRightTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 수량 칸을 눌러 직접 입력하기, 비웠을 때 되돌리기, +·-와 함께 쓰기, 잠금. */
@RunWith(AndroidJUnit4::class)
class QuantityStepperTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var quantity by mutableIntStateOf(7)
    private var isEditable by mutableStateOf(true)

    private val field get() = composeRule.onNodeWithContentDescription("수량 입력")

    @Before
    fun setUp() {
        composeRule.setContent {
            AllRightTheme {
                QuantityStepper(
                    quantity = quantity,
                    caption = "최대 12 SET",
                    canDecrease = isEditable,
                    canIncrease = isEditable,
                    isEditable = isEditable,
                    onDecrease = { quantity-- },
                    onIncrease = { quantity++ },
                    onQuantityChange = { quantity = it },
                )
            }
        }
    }

    @Test
    fun typedNumberReplacesQuantity() {
        field.performClick()
        field.performTextInput("12")
        field.performImeAction()

        assertEquals(12, quantity)
        field.assertTextEquals("12")
    }

    @Test
    fun clearedFieldRestoresQuantityBeforeEditing() {
        field.performClick()
        field.performTextInput("12")
        field.performTextClearance()

        assertEquals(7, quantity)
        field.performImeAction()
        field.assertTextEquals("7")
    }

    @Test
    fun leavingWithoutTypingKeepsQuantity() {
        field.performClick()
        field.performImeAction()

        assertEquals(7, quantity)
        field.assertTextEquals("7")
    }

    @Test
    fun onlyDigitsAreAcceptedAndLeadingZeroIsDropped() {
        field.performClick()
        field.performTextInput("0a5-")

        assertEquals(5, quantity)
        field.assertTextEquals("5")
    }

    @Test
    fun stepButtonsContinueFromTypedNumber() {
        field.performClick()
        field.performTextInput("20")
        composeRule.onNodeWithContentDescription("수량 늘리기").performClick()

        assertEquals(21, quantity)
        field.assertTextEquals("21")
    }

    @Test
    fun lockedFieldDropsDraftAndShowsQuantity() {
        field.performClick()
        composeRule.runOnIdle { isEditable = false }
        composeRule.waitForIdle()
        composeRule.runOnIdle { quantity = 3 }

        field.assertIsNotEnabled()
        composeRule.onNodeWithText("3").assertExists()
        field.assertTextEquals("3")
    }
}
