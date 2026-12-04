package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 부품 4개를 둔다.
 *
 * | 부품 코드 | 바코드 | 내 지점 재고 | 비고 |
 * |---|---|---|---|
 * | BRK-PAD-RR-001 | 8801234500011 | 12 SET | 일반 |
 * | HMC-EN-10042 | 8801234500028 | 8 EA | 일반 |
 * | ENG-OIL-5W30-1L | 8801234567890 | 0 EA | 재고 없음 |
 * | OIL-FLT-OLD-01 | 없음 | - | 사용 중지 |
 */
@Singleton
class FakeItemRepository @Inject constructor() : ItemRepository {

    private val items = listOf(
        Item("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "제동", "SET", 10, "8801234500011", active = true),
        Item("HMC-EN-10042", "엔진오일 필터", "엔진", "EA", 5, "8801234500028", active = true),
        Item("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "엔진/오일", "EA", 50, "8801234567890", active = true),
        Item("OIL-FLT-OLD-01", "구형 오일 필터", "엔진", "EA", 0, null, active = false),
    )

    override suspend fun lookup(code: String): Item {
        delay(FAKE_DELAY_MILLIS)
        val value = code.trim()
        return items.firstOrNull { it.sku == value }
            ?: items.firstOrNull { it.barcode == value }
            ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
    }
}
