package com.allright.app.data.item

import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class FakeItemRepositoryTest {

    private val repository = FakeItemRepository()

    @Test
    fun `부품 코드나 바코드로 같은 부품을 찾는다`() = runTest {
        assertEquals("BRK-PAD-RR-001", repository.lookup("BRK-PAD-RR-001").sku)
        assertEquals("BRK-PAD-RR-001", repository.lookup(" 8801234500011 ").sku)
    }

    @Test
    fun `사용 중지 부품도 찾되 active가 false다`() = runTest {
        assertFalse(repository.lookup("OIL-FLT-OLD-01").active)
    }

    @Test
    fun `없는 코드면 ITEM_NOT_FOUND를 던진다`() = runTest {
        try {
            repository.lookup("NO-SUCH-CODE")
            fail("예외가 나야 한다")
        } catch (e: ApiException) {
            assertEquals(ErrorCode.ITEM_NOT_FOUND, e.code)
        }
    }
}
