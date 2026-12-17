package com.allright.app.feature.scan

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BarcodeCameraTest {

    @Test
    fun `화면을 떠나 카메라를 놓을 때는 카메라를 쓸 수 없다고 알리지 않는다`() = runTest {
        var opened: String? = null
        var isUnavailable = false
        val job = launch {
            holdCamera(open = { "camera" }, onOpened = { opened = it }, onUnavailable = { isUnavailable = true })
        }
        runCurrent()

        job.cancelAndJoin()

        assertEquals("camera", opened)
        // 알리면 화면이 수동 입력 창을 열어 둔 채로 남는다.
        assertFalse(isUnavailable)
    }

    @Test
    fun `카메라를 열 수 없으면 알린다`() = runTest {
        var isOpened = false
        var isUnavailable = false

        holdCamera(
            open = { throw IllegalStateException("camera in use") },
            onOpened = { isOpened = true },
            onUnavailable = { isUnavailable = true },
        )

        assertFalse(isOpened)
        assertTrue(isUnavailable)
    }
}
