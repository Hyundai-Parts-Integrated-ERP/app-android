package com.allright.app.data.item

import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test
    fun `부품명이나 부품 코드로 사용 중인 부품만 찾는다`() = runTest {
        val byName = repository.searchItems(keyword = "브레이크", page = 0, size = 20)
        val byCode = repository.searchItems(keyword = "oil-flt", page = 0, size = 20)

        assertEquals(
            listOf("BRK-DSC-FR-001", "BRK-FLU-DOT4-1L", "BRK-PAD-FR-001", "BRK-PAD-RR-001"),
            byName.content.map { it.sku },
        )
        // 사용 중지된 OIL-FLT-OLD-01은 나오지 않는다.
        assertEquals(listOf("OIL-FLT-001"), byCode.content.map { it.sku })
    }

    @Test
    fun `검색어가 없으면 사용 중인 부품을 모두 페이지로 준다`() = runTest {
        val first = repository.searchItems(keyword = "", page = 0, size = 10)

        assertEquals(11L, first.totalElements)
        assertEquals(10, first.content.size)
        assertTrue(first.hasNext)
    }
}
