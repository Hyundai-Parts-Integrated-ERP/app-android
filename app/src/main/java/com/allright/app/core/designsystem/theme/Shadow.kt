package com.allright.app.core.designsystem.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

private val CardShadow = Shadow(
    radius = 10.dp,
    color = AllRightColors().main.copy(alpha = 0.07f),
    offset = DpOffset(x = 0.dp, y = 3.dp),
)

/** 카드 그림자. 그림자가 배경 아래에 깔리도록 `background`보다 앞에 붙인다. */
fun Modifier.cardShadow(shape: Shape = AllRightShapes.large): Modifier =
    dropShadow(shape = shape, shadow = CardShadow)
