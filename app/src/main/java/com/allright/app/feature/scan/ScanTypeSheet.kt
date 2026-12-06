package com.allright.app.feature.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.allright.app.R
import com.allright.app.core.designsystem.component.AllRightButton
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import com.allright.app.core.designsystem.theme.cardShadow

/** 하단 탭 "스캔"에서 고르는 스캔 종류. */
enum class ScanType { In, Out }

/**
 * 스캔 종류 선택 시트(피그마 "17 스캔 종류 선택"). 처음에는 입고가 골라져 있고, "다음"을 누르면 [onSelect]를 부른다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanTypeSheet(
    onDismiss: () -> Unit,
    onSelect: (ScanType) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(ScanType.In) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AllRightTheme.colors.sheet,
        dragHandle = null,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(start = 20.dp, top = 32.dp, end = 20.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "스캔 종류를\n선택해 주세요",
                    style = AllRightTheme.typography.title,
                    color = AllRightTheme.colors.text1,
                )
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ScanTypeCard(
                        chip = "IN · 도착 확정",
                        title = "입고 스캔",
                        description = "도착한 부품을 확인하고\n내 지점 재고에 추가합니다",
                        selected = selected == ScanType.In,
                        onClick = { selected = ScanType.In },
                    )
                    ScanTypeCard(
                        chip = "OUT · 작업 사용",
                        title = "출고 스캔",
                        description = "작업에 사용한 부품을\n내 지점 재고에서 차감합니다",
                        selected = selected == ScanType.Out,
                        onClick = { selected = ScanType.Out },
                    )
                }
                AllRightButton(text = "다음", onClick = { onSelect(selected) })
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 20.dp, end = 8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = "닫기",
                    tint = AllRightTheme.colors.text1,
                )
            }
        }
    }
}

/** 고르면 파란 테두리, 칩이 채워진다. */
@Composable
private fun ScanTypeCard(
    chip: String,
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AllRightTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .cardShadow()
            .clip(AllRightShapes.large)
            .background(colors.surface)
            .border(1.5.dp, if (selected) colors.main else colors.surface, AllRightShapes.large)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = chip,
            modifier = Modifier
                .background(if (selected) colors.main else colors.surface, CircleShape)
                .border(1.dp, colors.main, CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            style = AllRightTheme.typography.badge,
            color = if (selected) colors.surface else colors.main,
        )
        Text(text = title, style = AllRightTheme.typography.section, color = colors.text1)
        Text(text = description, style = AllRightTheme.typography.label, color = colors.text3)
    }
}
