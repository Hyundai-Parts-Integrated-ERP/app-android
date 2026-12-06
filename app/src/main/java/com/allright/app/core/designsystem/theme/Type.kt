package com.allright.app.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.allright.app.R

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

private fun textStyle(weight: FontWeight, size: Int, lineHeight: Int) = TextStyle(
    fontFamily = Pretendard,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp,
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    ),
)

/** 피그마 글자 스타일. 괄호 안은 쓰는 곳. */
@Immutable
data class AllRightTypography(
    /** 부품명, 큰 숫자 */
    val heading: TextStyle = textStyle(FontWeight.Bold, 24, 32),
    /** 화면 제목, 모달 제목 */
    val title: TextStyle = textStyle(FontWeight.Bold, 20, 28),
    /** 구역 제목 */
    val section: TextStyle = textStyle(FontWeight.Bold, 17, 24),
    /** 값, 버튼, 목록 제목 */
    val bodyBold: TextStyle = textStyle(FontWeight.Bold, 15, 22),
    /** 강조 본문 */
    val bodyMedium: TextStyle = textStyle(FontWeight.Medium, 15, 22),
    /** 라벨, 입력 */
    val body: TextStyle = textStyle(FontWeight.Normal, 15, 22),
    /** 단계, 링크 */
    val labelMedium: TextStyle = textStyle(FontWeight.Medium, 13, 18),
    /** 보조 글, 코드, 시각 */
    val label: TextStyle = textStyle(FontWeight.Normal, 13, 18),
    /** 탭 라벨 */
    val caption: TextStyle = textStyle(FontWeight.Normal, 12, 16),
    /** 뱃지 */
    val badge: TextStyle = textStyle(FontWeight.SemiBold, 12, 16),
)

internal val LocalAllRightTypography = staticCompositionLocalOf { AllRightTypography() }

/** Material 컴포넌트도 같은 글꼴을 쓰도록 연결한다. */
internal fun AllRightTypography.toMaterialTypography() = Typography(
    displayLarge = heading,
    displayMedium = heading,
    displaySmall = heading,
    headlineLarge = heading,
    headlineMedium = heading,
    headlineSmall = heading,
    titleLarge = title,
    titleMedium = section,
    titleSmall = bodyBold,
    bodyLarge = body,
    bodyMedium = body,
    bodySmall = label,
    labelLarge = bodyBold,
    labelMedium = caption,
    labelSmall = badge,
)
