package com.allright.app.navigation

import androidx.navigation.NavController

/**
 * 하단 탭 이동. 홈 위의 화면을 정리하되 각 탭의 상태는 저장했다가 돌아오면 되살린다.
 * 로그인 뒤에는 홈이 맨 아래 화면이라 홈까지 정리한다.
 */
fun NavController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo<HomeRoute> { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** 지금까지의 화면을 모두 지우고 이동한다. 로그인·로그아웃처럼 뒤로 돌아가면 안 될 때 쓴다. */
fun NavController.navigateClearingBackStack(route: Any) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
    }
}
