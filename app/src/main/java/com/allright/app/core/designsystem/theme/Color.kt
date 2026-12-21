package com.allright.app.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 피그마 `app/...` 색상 변수. 속성 이름은 변수 이름과 같다. */
@Immutable
data class AllRightColors(
    /** 웹 사이드탭·주 버튼과 같은 남색. 주 버튼에 쓴다. */
    val brand: Color = Color(0xFF060B1C),
    val brandDisabled: Color = Color(0xFFC5CAE0),
    /** 선택 표시(탭·하단 탭·링크·체크)에 쓰는 파랑. 웹도 선택 표시만 파랑이다. */
    val main: Color = Color(0xFF2043F9),
    val mainDisabled: Color = Color(0xFFBCC7FD),
    val banner: Color = Color(0xFFDDE2FC),
    val tint: Color = Color(0xFFEDF0FE),

    val surface: Color = Color(0xFFFFFFFF),
    val background: Color = Color(0xFFF7F8FD),
    val sheet: Color = Color(0xFFF8FAFF),
    val tile: Color = Color(0xFFF2F4F7),
    val secondary: Color = Color(0xFFE9ECF5),
    val border: Color = Color(0xFFE5E8EB),
    val divider: Color = Color(0xFFD1D6DB),

    val text1: Color = Color(0xFF181F28),
    val text2: Color = Color(0xFF4E5968),
    val text3: Color = Color(0xFF6B7684),
    val textDisabled: Color = Color(0xFFB0B9C1),

    val red: Color = Color(0xFFC62828),
    val redTint: Color = Color(0xFFFBF0F0),
    val dangerTint: Color = Color(0xFFFFEDED),
    val amber: Color = Color(0xFF9A5B00),
    val amberTint: Color = Color(0xFFFFF3D6),
    /** 알림 숫자. 웹 알림 배지와 같은 색 */
    val count: Color = Color(0xFFEC6344),

    val scan: Color = Color(0xFF333C4B),
)

internal val LocalAllRightColors = staticCompositionLocalOf { AllRightColors() }
