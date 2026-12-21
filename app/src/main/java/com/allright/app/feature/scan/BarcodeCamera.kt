package com.allright.app.feature.scan

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import kotlinx.coroutines.awaitCancellation

/**
 * 뒤쪽 카메라 화면과 바코드 인식. 카메라 권한이 있을 때만 그린다.
 * 화면(이 화면 기록의 수명)이 멈추면 카메라도 멈추고, 이 컴포저블이 사라지면 카메라를 놓는다.
 *
 * 인식은 ML Kit로 기기 안에서 한다. 모델은 Play 서비스가 받아 두는 것을 써서 앱 크기가 늘지 않는다.
 * 부품 라벨에 쓰는 EAN-13(13자리 숫자)과, SKU나 바코드 값을 그대로 담은 Code 128·QR만 읽는다(형식을 좁히면 더 빨리 읽는다).
 *
 * @param isTorchOn 플래시를 켤지. 플래시가 없는 카메라면 무시된다.
 * @param onTorchAvailable 카메라가 열리면 플래시가 있는지, 닫히면 false를 알려 준다.
 * @param onBarcode 화면에 보이는 바코드 값. 바코드가 보이는 동안 1초에 여러 번 불린다.
 * @param onUnavailable 뒤쪽 카메라를 열 수 없을 때(카메라가 없거나 다른 앱이 쓰는 중).
 */
@Composable
internal fun BarcodeCamera(
    isTorchOn: Boolean,
    onTorchAvailable: (Boolean) -> Unit,
    onBarcode: (String) -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val currentOnTorchAvailable by rememberUpdatedState(onTorchAvailable)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    var surfaceRequest by remember { mutableStateOf<SurfaceRequest?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(lifecycleOwner) {
        val provider = ProcessCameraProvider.awaitInstance(context)
        val scanner = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_CODE_128, Barcode.FORMAT_QR_CODE)
                .build(),
        )
        val executor = ContextCompat.getMainExecutor(context)
        val preview = Preview.Builder().build().apply {
            setSurfaceProvider { request -> surfaceRequest = request }
        }
        val analysis = ImageAnalysis.Builder()
            // 분석이 밀리면 지난 화면은 버리고 가장 최근 화면만 본다.
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply {
                setAnalyzer(
                    executor,
                    MlKitAnalyzer(listOf(scanner), ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL, executor) { result ->
                        result.getValue(scanner)
                            ?.firstNotNullOfOrNull { barcode -> barcode.rawValue?.trim()?.takeIf { it.isNotEmpty() } }
                            ?.let { currentOnBarcode(it) }
                    },
                )
            }
        try {
            holdCamera(
                open = { provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) },
                onOpened = { bound ->
                    camera = bound
                    currentOnTorchAvailable(bound.cameraInfo.hasFlashUnit())
                },
                onUnavailable = { currentOnUnavailable() },
            )
        } finally {
            provider.unbind(preview, analysis)
            scanner.close()
            currentOnTorchAvailable(false)
            camera = null
            surfaceRequest = null
        }
    }

    LaunchedEffect(camera, isTorchOn) {
        val current = camera ?: return@LaunchedEffect
        if (current.cameraInfo.hasFlashUnit()) current.cameraControl.enableTorch(isTorchOn)
    }

    surfaceRequest?.let { request ->
        CameraXViewfinder(
            surfaceRequest = request,
            modifier = modifier,
            // 카메라 화면을 다른 화면처럼 그린다.
            // 기본(EXTERNAL, SurfaceView)은 화면을 나갈 때 함께 흐려지지 않고 끝까지 남아 있다가 한 번에 사라진다.
            implementationMode = ImplementationMode.EMBEDDED,
            contentScale = ContentScale.Crop,
        )
    }
}

/**
 * [open]으로 카메라를 열고, 이 코루틴이 취소될 때(화면을 떠나거나 스캔 단계가 끝날 때)까지 붙잡아 둔다.
 * 뒤쪽 카메라가 없거나(IllegalArgumentException) 열 수 없으면(IllegalStateException) [onUnavailable]을 부른다.
 * 취소는 카메라 오류가 아니다. 취소 예외(CancellationException)도 IllegalStateException이라,
 * 붙잡아 두는 부분을 오류 처리 밖에 두어야 화면을 떠날 때 수동 입력 창을 열지 않는다.
 */
internal suspend fun <T> holdCamera(open: () -> T, onOpened: (T) -> Unit, onUnavailable: () -> Unit) {
    val opened = try {
        open()
    } catch (e: IllegalArgumentException) {
        onUnavailable()
        return
    } catch (e: IllegalStateException) {
        onUnavailable()
        return
    }
    onOpened(opened)
    awaitCancellation()
}
