package com.allright.app.feature.scan

import android.app.Activity
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButtonStyle
import com.allright.app.core.designsystem.component.AllRightDialog
import com.allright.app.core.designsystem.component.AllRightTextField
import com.allright.app.core.designsystem.component.requiredLabel
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow
import com.allright.app.data.item.displayPartCode

// 입고·출고 스캔이 함께 쓰는 부품. 화면은 기능마다 따로 두고, 겹치는 모양만 여기서 가져다 쓴다.

/** 왼쪽 이름, 오른쪽 값으로 된 한 줄. */
@Composable
internal fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = AllRightTheme.colors.text1,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = AllRightTheme.typography.body, color = AllRightTheme.colors.text3)
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = AllRightTheme.typography.bodyBold,
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}

/** 부품 이름과 코드·분류. 확인 화면 맨 위. */
@Composable
internal fun ItemHeader(
    name: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = name, style = AllRightTheme.typography.heading, color = AllRightTheme.colors.text1)
        Text(text = description, style = AllRightTheme.typography.body, color = AllRightTheme.colors.text3)
    }
}

/** 스캔 -> 정보 확인 -> 등록 완료 진행 표시. [current]는 지금 단계의 순서(0부터). */
@Composable
internal fun ProgressSteps(current: Int, modifier: Modifier = Modifier) {
    val steps = listOf(
        "스캔" to R.drawable.ic_barcode,
        "정보 확인" to R.drawable.ic_edit,
        "등록 완료" to R.drawable.ic_check,
    )
    val lineColor = AllRightTheme.colors.divider
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .drawBehind {
                // 동그라미 사이 선. 동그라미 중심에서 20dp 떨어진 곳부터 그린다.
                val stepWidth = size.width / steps.size
                val y = 16.dp.toPx()
                val gap = 20.dp.toPx()
                for (i in 0 until steps.lastIndex) {
                    drawLine(
                        color = lineColor,
                        start = Offset(stepWidth * (i + 0.5f) + gap, y),
                        end = Offset(stepWidth * (i + 1.5f) - gap, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
    ) {
        steps.forEachIndexed { index, (label, icon) ->
            val (background, iconColor, textColor) = when {
                index < current -> Triple(AllRightTheme.colors.tint, AllRightTheme.colors.main, AllRightTheme.colors.text3)
                index == current -> Triple(AllRightTheme.colors.main, AllRightTheme.colors.surface, AllRightTheme.colors.main)
                else -> Triple(AllRightTheme.colors.tile, AllRightTheme.colors.text3, AllRightTheme.colors.text3)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(background, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = iconColor,
                    )
                }
                Text(text = label, style = AllRightTheme.typography.labelMedium, color = textColor)
            }
        }
    }
}

/**
 * 수량 스테퍼. 1씩 늘리고 줄이거나, 숫자를 눌러 직접 입력한다. 제목([title])은 기본이 빨간 * 붙은 "수량"이다.
 * 범위 확인은 화면 상태가 하고, 벗어나면 [error]로 안내한다.
 *
 * @param isEditable false면 직접 입력할 수 없다(보내는 중 등).
 * @param onQuantityChange 직접 입력한 수량. 숫자를 다 지우면 입력하기 전 수량으로 부른다.
 */
@Composable
internal fun QuantityStepper(
    quantity: Int,
    caption: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    isEditable: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onQuantityChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    title: AnnotatedString = requiredLabel("수량"),
    error: String? = null,
) {
    // 입력 중인 글자. null이면 입력 중이 아니라 수량을 그대로 보여 준다.
    var draft by remember { mutableStateOf<String?>(null) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    // 키보드가 열려 있으면 숫자 칸까지만 보이게 스크롤돼서, 그 아래 안내까지 보이게 한다.
    LaunchedEffect(error, draft) {
        if (error == null || draft == null) return@LaunchedEffect
        withFrameNanos { } // 안내가 그려져 높이가 늘어난 뒤에 스크롤한다.
        bringIntoViewRequester.bringIntoView()
    }
    Column(
        modifier = modifier.bringIntoViewRequester(bringIntoViewRequester),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AllRightTheme.colors.tile, AllRightShapes.medium)
                .padding(start = 16.dp, top = 4.dp, end = 12.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = AllRightTheme.typography.bodyBold, color = AllRightTheme.colors.text1)
                Text(text = caption, style = AllRightTheme.typography.label, color = AllRightTheme.colors.text3)
            }
            StepButton(icon = R.drawable.ic_remove, description = "수량 줄이기", enabled = canDecrease) {
                draft = null
                onDecrease()
            }
            QuantityField(
                quantity = quantity,
                draft = draft,
                onDraftChange = { draft = it },
                onQuantityChange = onQuantityChange,
                enabled = isEditable,
                isError = error != null,
            )
            StepButton(icon = R.drawable.ic_add, description = "수량 늘리기", enabled = canIncrease) {
                draft = null
                onIncrease()
            }
        }
        if (error != null) {
            Text(text = error, style = AllRightTheme.typography.label, color = AllRightTheme.colors.red)
        }
    }
}

/**
 * 스테퍼 가운데의 숫자 입력 칸. 누르면 비워서 바로 새 숫자를 넣게 하고, 지금 수량은 흐리게 남겨 둔다.
 * 아무것도 넣지 않거나 다 지우면 입력하기 전 수량으로 돌아간다.
 */
@Composable
private fun QuantityField(
    quantity: Int,
    draft: String?,
    onDraftChange: (String?) -> Unit,
    onQuantityChange: (Int) -> Unit,
    enabled: Boolean,
    isError: Boolean,
) {
    val colors = AllRightTheme.colors
    val textStyle = AllRightTheme.typography.bodyBold.copy(textAlign = TextAlign.Center)
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    var quantityBeforeEdit by remember { mutableIntStateOf(quantity) }
    val borderColor = when {
        isError -> colors.red
        isFocused -> colors.main
        else -> colors.border
    }

    BasicTextField(
        value = draft ?: "$quantity",
        onValueChange = { value ->
            val number = value.filter { it in '0'..'9' }.take(MAX_QUANTITY_DIGITS).toIntOrNull()
            // +·-로 바꾼 뒤 이어서 입력하면 그 수량이 "입력하기 전 수량"이다.
            if (draft == null) quantityBeforeEdit = quantity
            onDraftChange(number?.toString().orEmpty())
            onQuantityChange(number ?: quantityBeforeEdit)
        },
        modifier = Modifier
            .width(56.dp)
            .onFocusChanged { state ->
                if (state.isFocused == isFocused) return@onFocusChanged
                isFocused = state.isFocused
                if (state.isFocused) quantityBeforeEdit = quantity
                onDraftChange(if (state.isFocused) "" else null)
            }
            .semantics { contentDescription = "수량 입력" },
        enabled = enabled,
        textStyle = textStyle.copy(
            color = when {
                isError -> colors.red
                enabled -> colors.text1
                else -> colors.textDisabled
            },
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        singleLine = true,
        cursorBrush = SolidColor(colors.main),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .background(colors.surface, AllRightShapes.small)
                    .border(if (isFocused || isError) 1.5.dp else 1.dp, borderColor, AllRightShapes.small)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (draft == "") {
                    Text(text = "$quantity", style = textStyle, color = colors.textDisabled, maxLines = 1)
                }
                innerTextField()
            }
        },
    )
}

/** 직접 입력할 수 있는 자릿수. 발주 요청의 최대 9,999개를 넘긴 것도 알아볼 수 있게 한 자리 더 둔다. */
private const val MAX_QUANTITY_DIGITS = 5

@Composable
private fun StepButton(
    @DrawableRes icon: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(AllRightShapes.small)
            .background(AllRightTheme.colors.surface)
            .clickable(enabled = enabled, onClickLabel = description, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            modifier = Modifier.size(20.dp),
            tint = if (enabled) AllRightTheme.colors.text1 else AllRightTheme.colors.textDisabled,
        )
    }
}

/**
 * 이름 아래에 가로 전체 폭의 선택 칸(웹 Select의 채움형). 선택 칸을 누르면 그 아래에 같은 폭으로 [options] 목록이 열린다.
 * - 닫혀 있을 때 회색 면 `tile`, 열렸을 때 한 단계 진한 `secondary`, 테두리는 오류일 때만 빨강
 * - 열리면 화살표가 위로 뒤집힌다
 * - [enabled]가 false면 글자가 흐려지고 눌리지 않는다
 *
 * @param placeholder 고르기 전 안내. 무엇을 고르는지 이름을 붙인다. 예: "사용 사유 선택"
 */
@Composable
internal fun <T> SelectRow(
    label: AnnotatedString,
    selected: T?,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    val colors = AllRightTheme.colors
    val typography = AllRightTheme.typography
    var expanded by remember { mutableStateOf(false) }
    // 펼친 목록을 선택 칸과 같은 폭으로 맞추려고 선택 칸 폭을 잰다.
    var boxWidthPx by remember { mutableIntStateOf(0) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = ARROW_ROTATION_MILLIS),
        label = "selectArrow",
    )
    Column(
        modifier = modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = label, style = typography.bodyBold, color = colors.text1)
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SELECT_BOX_HEIGHT)
                    .onSizeChanged { boxWidthPx = it.width }
                    .clip(AllRightShapes.small)
                    .background(if (expanded) colors.secondary else colors.tile)
                    .then(if (error != null) Modifier.border(1.dp, colors.red, AllRightShapes.small) else Modifier)
                    .clickable(enabled = enabled, onClickLabel = placeholder, role = Role.DropdownList) { expanded = true }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selected?.let(optionLabel) ?: placeholder,
                    modifier = Modifier.weight(1f),
                    style = typography.body,
                    color = when {
                        !enabled -> colors.textDisabled
                        selected == null -> colors.text3
                        else -> colors.text1
                    },
                )
                Icon(
                    painter = painterResource(R.drawable.ic_down),
                    contentDescription = null,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(arrowRotation),
                    tint = if (enabled) colors.text3 else colors.textDisabled,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .width(with(LocalDensity.current) { boxWidthPx.toDp() })
                    .heightIn(max = MENU_MAX_HEIGHT),
                shape = AllRightShapes.small,
                containerColor = colors.surface,
                tonalElevation = 0.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, colors.border),
            ) {
                options.forEach { option ->
                    SelectOption(
                        text = optionLabel(option),
                        isSelected = option == selected,
                        onClick = {
                            onSelect(option)
                            expanded = false
                        },
                    )
                }
            }
        }
        if (error != null) {
            Text(text = error, style = typography.label, color = colors.red)
        }
    }
}

/** 펼친 목록의 한 항목(웹 Select item). 고른 항목은 굵은 파랑, 누르고 있는 동안은 연한 파랑 바탕이다. */
@Composable
private fun SelectOption(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = AllRightTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                style = AllRightTheme.typography.body.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal),
                color = if (isSelected) colors.main else colors.text2,
            )
        },
        onClick = onClick,
        modifier = Modifier
            .height(SELECT_BOX_HEIGHT)
            .background(if (isPressed) colors.tint else Color.Transparent),
        contentPadding = PaddingValues(horizontal = 16.dp),
        interactionSource = interactionSource,
    )
}

/** 선택 칸과 목록 항목의 높이(웹 Select와 같음) */
private val SELECT_BOX_HEIGHT = 40.dp

/** 펼친 목록의 최대 높이. 넘치면 목록 안에서 스크롤한다. */
private val MENU_MAX_HEIGHT = 280.dp

/** 화살표가 뒤집히는 시간(웹 chevron과 같음) */
private const val ARROW_ROTATION_MILLIS = 150

/** 어두운 화면에서 상태 표시줄 아이콘을 밝게 바꾸고, 화면을 떠나면 되돌린다. */
@Composable
internal fun LightStatusBarIcons() {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (controller != null && wasLight != null) controller.isAppearanceLightStatusBars = wasLight
        }
    }
}

/**
 * 카메라 화면이 들어가는 네모 칸(피그마 "18 출고 스캔"의 바코드 인식 칸, 264×230).
 * 네 모서리는 둥글게 꺾인 흰 선(굵기 4, 둥근 끝, 모서리 반지름 12, 한쪽 길이 38)이고,
 * 안쪽 248×210 칸(반지름 6)을 [content]가 채운다(카메라, 카메라를 쓸 수 없다는 안내).
 */
@Composable
internal fun ScanFrame(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val cornerColor = AllRightTheme.colors.surface
    Box(
        modifier = modifier
            .size(width = 264.dp, height = 230.dp)
            .drawBehind {
                // 선 굵기의 절반만큼 안쪽으로 들여 그려야 칸 밖으로 넘치지 않는다.
                val inset = 2.dp.toPx()
                val arm = 38.dp.toPx()
                val radius = 12.dp.toPx()
                val left = inset
                val top = inset
                val right = size.width - inset
                val bottom = size.height - inset
                val path = Path().apply {
                    // 왼쪽 위
                    moveTo(left, top + arm)
                    lineTo(left, top + radius)
                    quadraticTo(left, top, left + radius, top)
                    lineTo(left + arm, top)
                    // 오른쪽 위
                    moveTo(right - arm, top)
                    lineTo(right - radius, top)
                    quadraticTo(right, top, right, top + radius)
                    lineTo(right, top + arm)
                    // 오른쪽 아래
                    moveTo(right, bottom - arm)
                    lineTo(right, bottom - radius)
                    quadraticTo(right, bottom, right - radius, bottom)
                    lineTo(right - arm, bottom)
                    // 왼쪽 아래
                    moveTo(left + arm, bottom)
                    lineTo(left + radius, bottom)
                    quadraticTo(left, bottom, left, bottom - radius)
                    lineTo(left, bottom - arm)
                }
                drawPath(path, cornerColor, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round))
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 248.dp, height = 210.dp)
                .clip(ScanBoxShape)
                .background(AllRightTheme.colors.textDisabled),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

/** 네모 칸 안쪽 칸의 모서리(피그마 반지름 6). */
private val ScanBoxShape = RoundedCornerShape(6.dp)

/**
 * 어두운 스캔 단계의 틀. 위에는 닫기와 제목, 아래에는 [content]를 가운데에 세로로 놓는다.
 * 화면이 낮으면(가로 모드, 분할 화면) 스크롤로 아래까지 내려갈 수 있다.
 */
@Composable
internal fun ScanLayout(
    title: String,
    onClose: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    LightStatusBarIcons()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AllRightTheme.colors.scan)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ScanTopBar(title = title, onClose = onClose, actions = actions)
        // 높이가 넉넉하면 최소 높이를 화면만큼 잡아 가운데에 두고, 낮으면 스크롤한다.
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = content,
            )
        }
    }
}

/** 스캔 단계 맨 위. 왼쪽 닫기, 가운데 제목, 오른쪽 [actions](플래시). */
@Composable
private fun ScanTopBar(title: String, onClose: () -> Unit, actions: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = "닫기",
                tint = AllRightTheme.colors.surface,
            )
        }
        Text(
            text = title,
            modifier = Modifier.align(Alignment.Center),
            style = AllRightTheme.typography.section,
            color = AllRightTheme.colors.surface,
        )
        Box(modifier = Modifier.align(Alignment.CenterEnd)) { actions() }
    }
}

/**
 * 부품 코드나 바코드 숫자를 직접 넣는 창. 열리면 바로 입력할 수 있게 포커스를 준다.
 * 대소문자와 하이픈은 맞추지 않아도 된다. 입력 칸은 대문자와 하이픈으로 보여 주고, 찾을 때 서버 형식으로 바꾼다.
 *
 * @param partCodes 하이픈 없이 입력할 때 하이픈 자리를 정하는 부품 코드 목록. 비어 있으면 대문자와 띄어쓰기만 바꿔 보여 준다.
 */
@Composable
internal fun CodeInputDialog(
    code: String,
    error: String?,
    isLookingUp: Boolean,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    partCodes: List<String> = emptyList(),
) {
    val focusRequester = remember { FocusRequester() }
    val visualTransformation = remember(partCodes) { partCodeVisualTransformation(partCodes) }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AllRightDialog(
        title = "부품 코드 입력",
        message = "부품 코드나 바코드 숫자를 입력해 주세요.",
        confirmText = if (isLookingUp) "찾는 중" else "찾기",
        onConfirm = onSubmit,
        onDismissRequest = onDismiss,
        dismissText = "취소",
    ) {
        AllRightTextField(
            value = code,
            onValueChange = onCodeChange,
            label = "부품 코드",
            modifier = Modifier.focusRequester(focusRequester),
            placeholder = "예: BRK-PAD-RR-001",
            errorMessage = error,
            visualTransformation = visualTransformation,
            // 부품 코드는 영문·숫자라 영문 키보드로 연다.
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        )
        // 화면 정의서 M-SCAN-IN 수동 입력 모달의 안내. 오류가 있으면 오류만 보인다.
        if (error == null) {
            Text(
                text = "대소문자 구분 없음 · 하이픈 자동",
                style = AllRightTheme.typography.label,
                color = AllRightTheme.colors.text3,
            )
        }
    }
}

/**
 * 입력한 부품 코드를 [displayPartCode] 모양으로 보여 준다. 넣은 하이픈만큼 커서 위치를 옮긴다.
 * 하이픈 앞에서는 커서가 하이픈 앞에 선다.
 */
private fun partCodeVisualTransformation(partCodes: List<String>) = VisualTransformation { text ->
    val display = displayPartCode(text.text, partCodes)
    val hyphens = display.hyphenBefore
    val offsetMapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int = offset + hyphens.count { it < offset }

        // i번째 하이픈은 보이는 글자에서 (입력 위치 + i)에 있다.
        override fun transformedToOriginal(offset: Int): Int =
            offset - hyphens.withIndex().count { (i, position) -> position + i < offset }
    }
    TransformedText(AnnotatedString(display.text), offsetMapping)
}

/** 입고·출고 확인에서 고친 내용이 있을 때 나가기 전에 묻는 창. */
@Composable
internal fun LeaveInputDialog(onLeave: () -> Unit, onDismiss: () -> Unit) {
    AllRightDialog(
        title = "입력한 내용을 지우고 나가시겠습니까?",
        message = "고친 수량과 사유, 메모가 사라집니다.",
        confirmText = "나가기",
        onConfirm = onLeave,
        onDismissRequest = onDismiss,
        dismissText = "계속 입력",
        confirmStyle = AllRightButtonStyle.DangerSolid,
    )
}

/**
 * 등록 완료 단계의 틀. 가운데에 체크 그림, [title], 결과 카드([cardContent])를 놓고 아래에 [buttons]를 둔다.
 * 화면이 낮으면(가로 모드, 큰 글꼴) 버튼은 그대로 두고 위쪽 내용만 스크롤한다.
 */
@Composable
internal fun DoneLayout(
    title: String,
    buttons: @Composable ColumnScope.() -> Unit,
    cardContent: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 높이가 넉넉하면 최소 높이를 화면만큼 잡아 가운데에 두고 낮으면 스크롤한다.
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    modifier = Modifier.size(80.dp),
                    tint = AllRightTheme.colors.main,
                )
                Text(text = title, style = AllRightTheme.typography.heading, color = AllRightTheme.colors.text1)
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .cardShadow()
                        .background(AllRightTheme.colors.surface, AllRightShapes.large)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = cardContent,
                )
            }
        }
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = buttons,
        )
    }
}
