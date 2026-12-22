package com.allright.app.feature.scan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.allright.app.R
import com.allright.app.core.designsystem.theme.AllRightShapes
import com.allright.app.core.designsystem.theme.AllRightTheme
import kotlinx.coroutines.delay

/**
 * 플래시 상태. 위쪽 바의 플래시 버튼([ScanTorchButton])과 카메라([BarcodeScanArea])가 함께 쓴다.
 * [isAvailable]은 카메라가 열리고 그 카메라에 플래시가 있을 때만 true다.
 */
@Stable
internal class ScanTorchState {
    var isOn by mutableStateOf(false)
    var isAvailable by mutableStateOf(false)
}

@Composable
internal fun rememberScanTorchState(): ScanTorchState = remember { ScanTorchState() }

/** 위쪽 바 오른쪽 플래시 버튼(피그마 Icon/flash-off). 플래시가 없는 카메라면 그리지 않는다. */
@Composable
internal fun ScanTorchButton(state: ScanTorchState) {
    if (!state.isAvailable) return
    IconButton(onClick = { state.isOn = !state.isOn }) {
        Icon(
            painter = painterResource(if (state.isOn) R.drawable.ic_flash else R.drawable.ic_flash_off),
            contentDescription = if (state.isOn) "플래시 끄기" else "플래시 켜기",
            tint = AllRightTheme.colors.surface,
        )
    }
}

/**
 * 스캔 단계 가운데(피그마 "18 출고 스캔"): 카메라가 든 네모 칸, 바코드 그림, 두 줄 안내, "수동 입력".
 * 처음 보일 때 카메라 권한을 묻고, 거절하거나 카메라를 쓸 수 없으면 네모 칸에 안내를 띄우고 수동 입력 창을 연다
 * (화면 정의서 "카메라 권한 거부·미지원 → 수동 입력 모드로 자동 전환").
 *
 * @param guide 평소 두 줄 안내. 예: "부품 바코드를 자동으로 인식합니다\n네모 칸에 맞게 바코드를 비춰 주세요"
 * @param notice 조회 결과 안내(등록되지 않은 부품 등). 있으면 [guide] 자리에 보여 준다.
 * @param isScanning false면(찾는 중, 입력 창이 열림) 읽은 바코드를 넘기지 않는다.
 * @param isCameraOn false면(수동 입력 창이 열림) 카메라를 닫는다. 입력하는 동안 카메라와 배터리를 쓰지 않고, 창을 닫으면 다시 연다.
 * @param torch 위쪽 바 플래시 버튼과 함께 쓰는 플래시 상태
 * @param onBarcode 새로 읽은 바코드. 같은 바코드를 계속 비추는 동안에는 다시 부르지 않는다.
 */
@Composable
internal fun BarcodeScanArea(
    guide: String,
    notice: String?,
    isScanning: Boolean,
    torch: ScanTorchState,
    isCameraOn: Boolean = true,
    onBarcode: (String) -> Unit,
    onCodeInputClick: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val currentOnCodeInputClick by rememberUpdatedState(onCodeInputClick)
    var access by remember { mutableStateOf(context.cameraAccess()) }
    val debouncer = remember { BarcodeDebouncer() }
    // 바코드를 새로 넘길 때마다 바뀐다. "인식하지 못했습니다" 안내를 처음부터 다시 잰다.
    var scanCount by remember { mutableIntStateOf(0) }
    var isNotRecognized by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        access = if (granted) CameraAccess.GRANTED else CameraAccess.DENIED
        if (!granted) currentOnCodeInputClick()
    }
    LaunchedEffect(Unit) {
        if (access == CameraAccess.UNKNOWN) permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    // 설정에서 권한을 켜고 돌아오면 카메라를 연다.
    LifecycleResumeEffect(access) {
        if (access == CameraAccess.DENIED && context.hasCameraPermission()) access = CameraAccess.GRANTED
        onPauseOrDispose {}
    }
    // 카메라를 비추고 있는데 한동안 아무 바코드도 넘기지 못하면 다른 방법을 안내한다.
    LaunchedEffect(access, isScanning, scanCount) {
        isNotRecognized = false
        if (access == CameraAccess.GRANTED && isScanning) {
            delay(NOT_RECOGNIZED_AFTER_MILLIS)
            isNotRecognized = true
        }
    }

    ScanFrame {
        when (access) {
            // 카메라 화면을 빼면 BarcodeCamera가 카메라를 놓는다(플래시도 꺼진다).
            CameraAccess.GRANTED -> if (isCameraOn) BarcodeCamera(
                isTorchOn = torch.isOn,
                onTorchAvailable = { torch.isAvailable = it },
                onBarcode = { code ->
                    // 찾는 중에도 계속 넣어야 같은 바코드를 비추고 있는 동안 다시 조회하지 않는다.
                    val isNew = debouncer.accept(code, SystemClock.elapsedRealtime())
                    if (isNew && isScanning) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        scanCount++
                        onBarcode(code)
                    }
                },
                onUnavailable = {
                    access = CameraAccess.UNAVAILABLE
                    currentOnCodeInputClick()
                },
                modifier = Modifier.fillMaxSize(),
            )
            CameraAccess.DENIED, CameraAccess.UNAVAILABLE -> CameraUnavailable(
                canOpenSettings = access == CameraAccess.DENIED,
                onOpenSettingsClick = { context.openAppSettings() },
            )
            CameraAccess.UNKNOWN -> Unit
        }
    }

    BarcodeBars()

    when {
        notice != null -> ScanNotice(message = notice)
        isNotRecognized -> ScanNotice(message = MESSAGE_NOT_RECOGNIZED)
        else -> Text(
            text = if (access == CameraAccess.GRANTED || access == CameraAccess.UNKNOWN) guide else MESSAGE_USE_CODE_INPUT,
            style = AllRightTheme.typography.section,
            color = AllRightTheme.colors.surface,
            textAlign = TextAlign.Center,
        )
    }

    // 피그마처럼 안내와 "수동 입력" 사이를 한 칸(24) 더 띄운다.
    Spacer(modifier = Modifier.height(24.dp))
    CodeInputButton(onClick = onCodeInputClick)
}

/** 카메라 권한과 카메라 상태. */
private enum class CameraAccess {
    /** 아직 묻지 않았다. 화면이 보이면 바로 묻는다. */
    UNKNOWN,
    GRANTED,
    DENIED,

    /** 카메라가 없거나 열 수 없다. */
    UNAVAILABLE,
}

private fun Context.cameraAccess(): CameraAccess = when {
    !packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) -> CameraAccess.UNAVAILABLE
    hasCameraPermission() -> CameraAccess.GRANTED
    else -> CameraAccess.UNKNOWN
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** 이 앱의 설정 화면. 한 번 거절하면 앱에서 다시 물을 수 없어 설정에서 켜야 한다. */
private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** 네모 칸 아래 바코드 그림(피그마 Barcode, 56×48). */
@Composable
private fun BarcodeBars() {
    Icon(
        painter = painterResource(R.drawable.ic_barcode_bars),
        contentDescription = null,
        modifier = Modifier.size(width = 56.dp, height = 48.dp),
        tint = AllRightTheme.colors.surface,
    )
}

/** 네모 칸 안(밝은 회색): 카메라를 쓸 수 없을 때의 안내. 권한을 거절했으면 설정으로 가는 버튼을 둔다. */
@Composable
private fun CameraUnavailable(canOpenSettings: Boolean, onOpenSettingsClick: () -> Unit) {
    val colors = AllRightTheme.colors
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_camera_off),
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = colors.scan,
        )
        Text(text = "카메라를 쓸 수 없습니다", style = AllRightTheme.typography.bodyBold, color = colors.scan)
        if (canOpenSettings) {
            Text(
                text = "설정에서 카메라 권한 켜기",
                modifier = Modifier
                    .clip(AllRightShapes.small)
                    .clickable(role = Role.Button, onClick = onOpenSettingsClick)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                style = AllRightTheme.typography.labelMedium,
                color = colors.main,
            )
        }
    }
}

/** 조회 결과 안내. 두 줄 안내 자리에 노란 상자로 보인다. 문장이 끝나는 마침표 뒤에서 줄을 나눈다. */
@Composable
private fun ScanNotice(message: String) {
    Text(
        text = message.replace(". ", ".\n"),
        modifier = Modifier
            .fillMaxWidth()
            .background(AllRightTheme.colors.amberTint, AllRightShapes.medium)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        style = AllRightTheme.typography.labelMedium,
        color = AllRightTheme.colors.amber,
        textAlign = TextAlign.Center,
    )
}

/** 부품 코드 입력 창을 여는 "수동 입력" 글자 버튼(피그마 "번호로 입력", 15 굵게, 밑줄). */
@Composable
private fun CodeInputButton(onClick: () -> Unit) {
    Text(
        text = "수동 입력",
        modifier = Modifier
            .clip(AllRightShapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        style = AllRightTheme.typography.bodyBold.copy(textDecoration = TextDecoration.Underline),
        color = AllRightTheme.colors.surface,
    )
}

private const val NOT_RECOGNIZED_AFTER_MILLIS = 10_000L
private const val MESSAGE_NOT_RECOGNIZED = "바코드를 인식하지 못했습니다.\n다시 비추거나 수동으로 입력해 주세요"
private const val MESSAGE_USE_CODE_INPUT = "카메라 없이 스캔하려면\n수동 입력으로 부품 코드를 입력해 주세요"

@Preview(heightDp = 760, backgroundColor = 0xFF333C4B, showBackground = true)
@Composable
private fun CameraUnavailablePreview() {
    AllRightTheme {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ScanFrame { CameraUnavailable(canOpenSettings = true, onOpenSettingsClick = {}) }
            BarcodeBars()
            ScanNotice(message = "등록되지 않은 부품입니다. 코드를 다시 확인해 주세요")
            Spacer(modifier = Modifier.height(24.dp))
            CodeInputButton(onClick = {})
        }
    }
}
