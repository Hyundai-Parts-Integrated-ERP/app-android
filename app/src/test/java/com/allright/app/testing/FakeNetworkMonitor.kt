package com.allright.app.testing

import com.allright.app.core.network.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow

/** 테스트에서 연결 상태를 바꿀 수 있는 [NetworkMonitor]. 처음에는 연결돼 있다. */
class FakeNetworkMonitor : NetworkMonitor {
    override val isOnline = MutableStateFlow(true)
}
