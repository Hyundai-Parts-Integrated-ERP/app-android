package com.allright.app.feature.splash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.allright.app.core.designsystem.theme.AllRightTheme

/**
 * 스플래시(피그마 "01 스플래시"). 세션을 되살리는 동안 보인다.
 * 로고 이미지는 앱 아이콘 파일을 받으면 넣는다.
 */
@Composable
fun SplashScreen(
    onNavigate: (SplashDestination) -> Unit,
    viewModel: SplashViewModel = hiltViewModel(),
) {
    val destination by viewModel.destination.collectAsStateWithLifecycle()
    LaunchedEffect(destination) {
        destination?.let(onNavigate)
    }
    SplashContent()
}

@Composable
private fun SplashContent() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AllRightTheme.colors.splash),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "AllRight",
            style = AllRightTheme.typography.heading,
            color = Color.White,
        )
    }
}

@Preview
@Composable
private fun SplashContentPreview() {
    AllRightTheme {
        SplashContent()
    }
}
