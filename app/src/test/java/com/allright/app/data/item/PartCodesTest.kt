package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.model.Page
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.testing.DisconnectedItems
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PartCodesTest {

    /** 부품 목록을 몇 번 불렀는지 센다. */
    private class CountingItems(private val fake: ItemRepository = FakeItemRepository()) : ItemRepository by fake {
        var searchCount = 0
        override suspend fun searchItems(keyword: String, page: Int, size: Int): Page<Item> {
            searchCount++
            return fake.searchItems(keyword, page, size)
        }
    }

    private val items = CountingItems()

    /** [block]이 던진 [ApiException]. 던지지 않으면 테스트를 실패시킨다. */
    private suspend fun errorOf(block: suspend () -> Unit): ApiException {
        try {
            block()
        } catch (e: ApiException) {
            return e
        }
        fail("ApiException이 나야 한다")
        throw AssertionError()
    }

    @Test
    fun `대문자로 바꾸고 띄어쓰기는 하이픈으로 바꾼다`() {
        assertEquals("BRK-PAD-RR-001", formatPartCode("brk pad rr 001"))
        assertEquals("ENG-OIL-5W30-1L", formatPartCode("  eng  oil-5w30 - 1l "))
        assertEquals("BRK-PAD", formatPartCode("brk--pad-"))
    }

    @Test
    fun `입력 칸에는 대문자로, 띄어쓰기는 하이픈으로 보여 준다`() {
        assertEquals(PartCodeDisplay("BRK-PAD-", emptyList()), displayPartCode("brk pad ", PART_CODES))
    }

    @Test
    fun `하이픈 없이 입력하면 맞는 부품들이 모두 하이픈을 두는 자리에 넣어 보여 준다`() {
        assertEquals(PartCodeDisplay("BRK-PAD-R", listOf(3, 6)), displayPartCode("brkpadr", PART_CODES))
        assertEquals(PartCodeDisplay("BRK-PAD-RR-001", listOf(3, 6, 8)), displayPartCode("brkpadrr001", PART_CODES))
        assertEquals(PartCodeDisplay("BAT-12V-6", listOf(3, 6)), displayPartCode("bat12v6", PART_CODES))
    }

    @Test
    fun `마지막 글자 뒤에는 하이픈을 넣지 않는다`() {
        assertEquals(PartCodeDisplay("BRK", emptyList()), displayPartCode("brk", PART_CODES))
    }

    @Test
    fun `부품마다 하이픈 자리가 다르면 그 자리는 비워 둔다`() {
        // ENG-OIL-5W30-1L, ENGX-1: ENG 뒤 하이픈이 한쪽에만 있다.
        assertEquals(PartCodeDisplay("ENGO", emptyList()), displayPartCode("engo", listOf("ENG-OIL-5W30-1L", "ENGO-1")))
    }

    @Test
    fun `맞는 부품이 없거나 숫자만 입력하면 그대로 보여 준다`() {
        assertEquals(PartCodeDisplay("XYZ123", emptyList()), displayPartCode("xyz123", PART_CODES))
        assertEquals(PartCodeDisplay("2000000000022", emptyList()), displayPartCode("2000000000022", PART_CODES))
        assertEquals(PartCodeDisplay("BRKPAD", emptyList()), displayPartCode("brkpad", emptyList()))
    }

    @Test
    fun `받아 둔 부품 코드가 있으면 하이픈 없는 입력을 목록을 다시 받지 않고 찾는다`() = runTest {
        assertEquals("BRK-PAD-RR-001", items.lookupPartCode("brkpadrr001", PART_CODES).sku)
        assertEquals(0, items.searchCount)
    }

    @Test
    fun `사용 중인 부품 코드 목록을 받는다`() = runTest {
        val codes = items.activePartCodes()

        assertTrue("BRK-PAD-RR-001" in codes)
        assertTrue("OIL-FLT-OLD-01" !in codes)
    }

    @Test
    fun `소문자로 입력한 부품 코드를 찾는다`() = runTest {
        assertEquals("BRK-PAD-RR-001", items.lookupPartCode("brk-pad-rr-001").sku)
        assertEquals(0, items.searchCount)
    }

    @Test
    fun `하이픈 없이 입력한 부품 코드는 부품 목록에서 찾는다`() = runTest {
        assertEquals("BRK-PAD-RR-001", items.lookupPartCode("brkpadrr001").sku)
        assertEquals("BAT-12V-60", items.lookupPartCode("BAT12V60").sku)
    }

    @Test
    fun `끝에 남은 하이픈과 띄어쓰기는 빼고 찾는다`() = runTest {
        assertEquals("BRK-PAD-RR-001", items.lookupPartCode("brk pad rr 001 ").sku)
        assertEquals(0, items.searchCount)
    }

    @Test
    fun `바코드 숫자는 부품 목록을 찾지 않는다`() = runTest {
        assertEquals("BRK-PAD-RR-001", items.lookupPartCode("2000000000022").sku)

        val error = errorOf { items.lookupPartCode("2000000009999") }
        assertEquals(ErrorCode.ITEM_NOT_FOUND, error.code)
        assertEquals(0, items.searchCount)
    }

    @Test
    fun `목록에도 없으면 처음 조회의 오류를 던진다`() = runTest {
        val error = errorOf { items.lookupPartCode("nopart") }
        assertEquals(ErrorCode.ITEM_NOT_FOUND, error.code)
    }

    @Test
    fun `연결 실패는 목록을 찾지 않고 그대로 던진다`() = runTest {
        val error = errorOf { DisconnectedItems().lookupPartCode("brkpadrr001") }
        assertEquals(ErrorCode.NETWORK_ERROR, error.code)
    }

    /** [extra] 코드는 서버처럼 정확히 같을 때만 찾고, 조회한 코드를 차례로 남긴다. 나머지는 목업 그대로다. */
    private class ExactItems(private val extra: Map<String, Item>) : ItemRepository by FakeItemRepository() {
        val lookups = mutableListOf<String>()
        private val fake = FakeItemRepository()
        override suspend fun lookup(code: String): Item {
            lookups += code
            return extra[code] ?: fake.lookup(code)
        }
    }

    @Test
    fun `카메라로 읽은 코드는 바꾸지 않고 먼저 그대로 찾는다`() = runTest {
        val qrItem = Item("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "제동", "SET", 35000, 10, "qr-brk-01", active = true)
        val exact = ExactItems(mapOf("qr-brk-01" to qrItem))

        assertEquals("BRK-PAD-RR-001", exact.lookupPartCode("qr-brk-01", PART_CODES).sku)
        assertEquals(listOf("qr-brk-01"), exact.lookups)
    }

    @Test
    fun `원문과 정확히 같은 부품 코드가 있으면 받아 둔 목록으로 바꾸지 않는다`() = runTest {
        val inactive = Item("AB-CD", "구형 부품", "기타", "EA", 1000, 0, null, active = false)
        val exact = ExactItems(mapOf("AB-CD" to inactive))

        assertEquals("AB-CD", exact.lookupPartCode("AB-CD", listOf("A-BCD")).sku)
    }

    private companion object {
        val PART_CODES = listOf("BAT-12V-60", "BRK-PAD-FR-001", "BRK-PAD-RR-001", "ENG-OIL-5W30-1L")
    }
}
