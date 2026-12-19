package com.allright.app.navigation

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 탭 상태 저장·복원, 세션이 바뀔 때 저장 상태 정리, 발주 요청 뒤 발주 현황 이동. 실제 화면 대신 빈 화면에 같은 경로를 쓴다. */
@RunWith(AndroidJUnit4::class)
class NavControllerExtTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    @Before
    fun setUp() {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(navController = navController, startDestination = SplashRoute) {
                composable<SplashRoute> {}
                composable<LoginRoute> {}
                composable<HomeRoute> {}
                composable<InventoryRoute> {}
                composable<MyRoute> {}
                composable<WorkLogRoute> {}
                composable<NotificationRoute> {}
                composable<ScanOutRoute> {}
                composable<OrderRequestRoute> {}
                composable<OrderListRoute> {}
            }
        }
    }

    @Test
    fun tabStateIsRestoredWithinSession() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigateToTab(MyRoute) }
        val myEntryId = currentEntryId()
        val probe = attachProbe()

        navigate { navigateToTab(InventoryRoute) }
        navigate { navigateToTab(MyRoute) }

        assertEquals(myEntryId, currentEntryId())
        assertFalse(probe.isCleared)
    }

    @Test
    fun sessionEndDropsSavedTabState() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigateToTab(MyRoute) }
        val myEntryId = currentEntryId()
        val probe = attachProbe()
        navigate { navigateToTab(InventoryRoute) }

        // 다른 탭에 있을 때 세션이 끝나고 다른 사람이 로그인
        navigate { navigateClearingBackStack(SplashRoute) }
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigateToTab(MyRoute) }

        assertNotEquals(myEntryId, currentEntryId())
        assertTrue(probe.isCleared)
    }

    @Test
    fun sessionEndDropsScreenSavedAboveHome() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigate(WorkLogRoute()) }
        navigate { navigateToTab(MyRoute) }

        navigate { navigateClearingBackStack(SplashRoute) }
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigateToTab(MyRoute) }
        navigate { navigateToTab(HomeRoute) }

        assertTrue(navController.currentDestination!!.hasRoute(HomeRoute::class))
        assertEquals(1, navController.currentBackStack.value.count { it.destination !is NavGraph })
    }

    @Test
    fun tabFromNonTabScreenDoesNotSaveThatScreen() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigate(NotificationRoute) }

        navigate { navigateToTabClosingCurrent(InventoryRoute) }
        assertTrue(navController.currentDestination!!.hasRoute(InventoryRoute::class))

        // 홈 탭을 눌러도 알림 화면이 홈 위에 되살아나지 않는다.
        navigate { navigateToTab(HomeRoute) }
        assertTrue(navController.currentDestination!!.hasRoute(HomeRoute::class))
        assertEquals(1, navController.currentBackStack.value.count { it.destination !is NavGraph })
    }

    @Test
    fun tabFromNonTabScreenRestoresThatTabState() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigateToTab(InventoryRoute) }
        val inventoryEntryId = currentEntryId()
        navigate { navigateToTab(HomeRoute) }
        navigate { navigate(NotificationRoute) }

        navigate { navigateToTabClosingCurrent(InventoryRoute) }

        assertEquals(inventoryEntryId, currentEntryId())
    }

    @Test
    fun orderListAfterRequestDoesNotSaveRequestScreen() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigate(ScanOutRoute) }
        navigate { navigate(OrderRequestRoute(sku = "BAT-12V-60")) }

        // 발주 요청을 마치면 발주 현황으로 간다.
        navigate { navigateToOrderList() }
        assertTrue(navController.currentDestination!!.hasRoute(OrderListRoute::class))

        // 홈 탭을 눌러도 끝난 발주 요청 화면이 홈 위에 되살아나지 않는다.
        navigate { navigateToTab(HomeRoute) }
        assertTrue(navController.currentDestination!!.hasRoute(HomeRoute::class))
        assertEquals(1, navController.currentBackStack.value.count { it.destination !is NavGraph })
    }

    @Test
    fun inventoryFromNotificationPassesDetailSku() {
        navigate { navigateClearingBackStack(HomeRoute) }
        navigate { navigate(NotificationRoute) }

        // 재고 부족 알림을 누르면 재고 탭으로 가고, 열어 줄 부품 코드를 재고 화면 기록에 남긴다.
        navigate { navigateToInventory("BAT-12V-60") }
        assertTrue(navController.currentDestination!!.hasRoute(InventoryRoute::class))
        val sku = composeRule.runOnIdle {
            navController.currentBackStackEntry!!.savedStateHandle.get<String>(INVENTORY_DETAIL_SKU_KEY)
        }
        assertEquals("BAT-12V-60", sku)

        // 알림 화면은 저장되지 않아 홈 탭을 눌러도 홈만 남는다.
        navigate { navigateToTab(HomeRoute) }
        assertEquals(1, navController.currentBackStack.value.count { it.destination !is NavGraph })
    }

    private fun navigate(block: NavHostController.() -> Unit) {
        composeRule.runOnIdle { navController.block() }
        composeRule.waitForIdle()
    }

    private fun currentEntryId(): String = composeRule.runOnIdle { navController.currentBackStackEntry!!.id }

    /** 지금 화면 기록에 ViewModel을 하나 붙여, 그 화면 상태가 지워졌는지(onCleared) 본다. */
    private fun attachProbe(): ProbeViewModel = composeRule.runOnIdle {
        ViewModelProvider(navController.currentBackStackEntry!!)[ProbeViewModel::class.java]
    }
}

class ProbeViewModel : ViewModel() {
    var isCleared = false
        private set

    override fun onCleared() {
        isCleared = true
    }
}
