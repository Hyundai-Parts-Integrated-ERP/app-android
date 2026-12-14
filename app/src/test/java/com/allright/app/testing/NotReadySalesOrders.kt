package com.allright.app.testing

import com.allright.app.data.salesorder.SalesOrderRepository

/** 취소·입고 확인을 할 수 없는 상황. 나머지는 [orders]가 처리한다. */
class NotReadySalesOrders(private val orders: SalesOrderRepository) : SalesOrderRepository by orders {
    override val supportsCancel: Boolean = false
    override val supportsReceive: Boolean = false
}
