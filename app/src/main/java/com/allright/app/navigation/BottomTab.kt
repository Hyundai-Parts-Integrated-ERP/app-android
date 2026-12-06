package com.allright.app.navigation

import androidx.annotation.DrawableRes
import com.allright.app.R

/**
 * 하단 탭 다섯 칸. 스캔은 화면이 아니라 입고·출고 선택 시트를 열어서 `route`가 없다.
 */
enum class BottomTab(
    val label: String,
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
    val route: Any?,
) {
    Home("홈", R.drawable.ic_home, R.drawable.ic_home_on, HomeRoute),
    Scan("스캔", R.drawable.ic_barcode, R.drawable.ic_barcode, null),
    Inventory("재고", R.drawable.ic_stock, R.drawable.ic_stock_on, InventoryRoute),
    Order("발주", R.drawable.ic_order, R.drawable.ic_order_on, OrderListRoute),
    My("마이", R.drawable.ic_my, R.drawable.ic_my_on, MyRoute),
}
