package com.allright.app.data.inventory

import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.StockStatus
import com.allright.app.core.model.UsageReason
import com.allright.app.core.network.NetworkModule
import com.allright.app.core.network.PageResponse
import com.allright.app.core.network.toPage
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

/** 서버 재고 응답(로컬 서버에서 받은 모양)을 앱 모델로 바꾸는지 확인한다. */
class InventoryResponsesTest {

    private val json = NetworkModule.provideJson()

    @Test
    fun `서버 단건 재고 응답을 읽고 상태는 앱이 현재고로 다시 계산한다`() {
        val stock = json.decodeFromString<StockResponse>(
            """{"sku":"BAT-12V-60","itemName":"배터리 12V 60Ah","unit":"EA","itemActive":true,""" +
                """"warehouseCode":"WH-BR-001","warehouseName":"서울 강남지점","currentQuantity":0,"reservedQuantity":0,""" +
                """"availableQuantity":0,"safetyStock":15,"safetyStockOverride":null,"excessThreshold":null,""" +
                """"status":"OUT","lastMovedAt":null,"version":0}""",
        ).toModel()

        assertEquals("배터리 12V 60Ah", stock.itemName)
        assertEquals("EA", stock.unit)
        assertEquals(15, stock.safetyStock)
        assertEquals(StockStatus.OUT, stock.status)
    }

    @Test
    fun `비어 온 부품명과 단위와 안전재고와 사용 여부는 화면이 쓰는 기본값으로 채운다`() {
        val stock = json.decodeFromString<StockResponse>(
            """{"sku":"NEW-PART-01","itemName":null,"unit":null,"itemActive":null,"warehouseCode":"WH-BR-001",""" +
                """"warehouseName":"서울 강남지점","currentQuantity":3,"availableQuantity":3,"safetyStock":null,"version":1}""",
        ).toModel()

        assertEquals("NEW-PART-01", stock.itemName)
        assertEquals("", stock.unit)
        assertEquals(0, stock.safetyStock)
        assertTrue(stock.itemActive)
        assertEquals(StockStatus.NORMAL, stock.status)
    }

    @Test
    fun `발주 서비스가 응답하지 않으면 도착 대기 건수가 없고 부품명이 없는 이동은 SKU로 보여 준다`() {
        val summary = json.decodeFromString<MobileSummaryResponse>(
            """{"awaitingReceiptCount":null,"lowStockSkuCount":2,"unavailableServices":["SALES"],""" +
                """"recentMovements":[{"id":7,"occurredAt":"2026-12-10T01:38:07.125923Z","type":"OUTBOUND",""" +
                """"quantity":-3,"sku":"BAT-12V-60","itemName":null}]}""",
        ).toModel()

        assertNull(summary.awaitingReceiptCount)
        assertEquals(2, summary.lowStockSkuCount)
        val movement = summary.recentMovements.single()
        assertEquals("BAT-12V-60", movement.itemName)
        assertEquals(-3, movement.quantity)
        assertEquals(StockMovementType.OUTBOUND, movement.type)
        assertEquals(OffsetDateTime.parse("2026-12-10T01:38:07.125923Z"), movement.occurredAt)
    }

    @Test
    fun `부품 상세의 이동에는 상세의 부품 코드와 이름과 단위를 채운다`() {
        val detail = json.decodeFromString<StockItemDetailResponse>(
            """{"sku":"BAT-12V-60","itemName":"배터리 12V 60Ah","category":"전장","unit":"EA","itemActive":true,""" +
                """"warehouses":[{"warehouseCode":"WH-BR-001","warehouseName":"서울 강남지점","currentQuantity":5,""" +
                """"availableQuantity":5,"safetyStock":null}],""" +
                """"recentMovements":[{"id":3,"occurredAt":"2026-12-09T05:00:00Z","type":"INBOUND","quantity":4,""" +
                """"warehouseCode":"WH-BR-001","performedBy":"BR002","performedByName":"정민수"}]}""",
        ).toModel()

        assertEquals(0, detail.warehouses.single().safetyStock)
        val movement = detail.recentMovements.single()
        assertEquals("BAT-12V-60" to "배터리 12V 60Ah", movement.sku to movement.itemName)
        assertEquals("EA", movement.unit)
    }

    @Test
    fun `페이지 응답을 앱 페이지로 바꾸고 다음 페이지가 있는지 계산한다`() {
        val page = json.decodeFromString<PageResponse<StockResponse>>(
            """{"content":[],"page":0,"size":20,"totalElements":25,"totalPages":2}""",
        ).toPage { it.toModel() }

        assertTrue(page.hasNext)
        assertFalse(page.copy(page = 1).hasNext)
    }

    @Test
    fun `출고 요청 본문에는 비어 있는 작업 번호와 메모를 넣지 않는다`() {
        val body = json.encodeToString(
            FieldOutboundBody("BAT-12V-60", "WH-BR-001", 2, UsageReason.REPAIR, workOrderNo = null, memo = null),
        )

        assertEquals("""{"sku":"BAT-12V-60","warehouseCode":"WH-BR-001","quantity":2,"usageReason":"REPAIR"}""", body)
    }
}
