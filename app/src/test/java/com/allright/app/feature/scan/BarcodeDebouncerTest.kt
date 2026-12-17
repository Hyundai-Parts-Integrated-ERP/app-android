package com.allright.app.feature.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeDebouncerTest {

    private val debouncer = BarcodeDebouncer(windowMillis = 1_000)

    @Test
    fun `같은 바코드를 계속 비추는 동안에는 처음 한 번만 넘긴다`() {
        assertTrue(debouncer.accept("2000000000022", nowMillis = 0))
        // 카메라는 1초에 여러 번 같은 결과를 준다. 계속 보이는 동안은 1초가 넘게 지나도 새로 읽은 것이 아니다.
        assertFalse(debouncer.accept("2000000000022", nowMillis = 300))
        assertFalse(debouncer.accept("2000000000022", nowMillis = 900))
        assertFalse(debouncer.accept("2000000000022", nowMillis = 1_500))
    }

    @Test
    fun `1초 넘게 보이지 않다가 다시 비추면 새로 읽은 것으로 본다`() {
        assertTrue(debouncer.accept("2000000000022", nowMillis = 0))

        assertTrue(debouncer.accept("2000000000022", nowMillis = 1_000))
    }

    @Test
    fun `다른 바코드는 바로 넘긴다`() {
        assertTrue(debouncer.accept("2000000000022", nowMillis = 0))

        assertTrue(debouncer.accept("2000000000015", nowMillis = 100))
        assertTrue(debouncer.accept("2000000000022", nowMillis = 200))
    }
}
