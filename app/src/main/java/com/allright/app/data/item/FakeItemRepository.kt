package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.model.Page
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버 없이 화면을 만들기 위한 목업 저장소. 부품 12개를 둔다.
 * 지점 재고가 있는 시드 부품 9종과 팀 API 예시 부품(HMC-EN-10042), 사용 중지 부품(OIL-FLT-OLD-01),
 * 지점 재고가 없는 시드 부품(BRK-DSC-FR-001)이다.
 * 바코드는 server-item의 시연용 바코드(Flyway V2)와 같게 두어, 같은 바코드 그림으로 목업과 서버를 모두 확인할 수 있다.
 *
 * | 부품 코드 | 바코드 | 내 지점 재고 | 비고 |
 * |---|---|---|---|
 * | BRK-PAD-RR-001 | 2000000000022 | 12 SET | 일반 |
 * | HMC-EN-10042 | 8801234500028 | 8 EA | 일반 |
 * | ENG-OIL-5W30-1L | 2000000000015 | 0 EA | 재고 없음 |
 * | OIL-FLT-OLD-01 | 없음 | 2 EA | 사용 중지 |
 * | BRK-PAD-FR-001 | 없음 | 8 SET | SO-2026-0003 |
 * | BRK-FLU-DOT4-1L | 없음 | 22 EA | SO-2026-0002 |
 * | BAT-12V-60 | 없음 | 5 EA | SO-2026-0003 |
 * | OIL-FLT-001 | 없음 | 45 EA | 일반 |
 * | AIR-FLT-002 | 없음 | 28 EA | 일반 |
 * | WPR-BLD-24 | 없음 | 18 EA | 일반 |
 * | WSH-FLU-2L | 없음 | 38 EA | 일반 |
 * | BRK-DSC-FR-001 | 없음 | 재고 행 없음 | SO-2026-0007(반려) |
 *
 * 단가는 시드 값이고, 시드에 없는 HMC-EN-10042·OIL-FLT-OLD-01만 목업 값이다.
 */
@Singleton
class FakeItemRepository @Inject constructor() : ItemRepository {

    private val items = listOf(
        Item("BRK-PAD-RR-001", "브레이크 패드 (후륜)", "제동", "SET", 35000, 10, "2000000000022", active = true),
        Item("HMC-EN-10042", "엔진오일 필터", "엔진", "EA", 12000, 5, "8801234500028", active = true),
        Item("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "엔진/오일", "EA", 8500, 50, "2000000000015", active = true),
        Item("OIL-FLT-OLD-01", "구형 오일 필터", "엔진", "EA", 2800, 0, null, active = false),
        Item("BRK-PAD-FR-001", "브레이크 패드 (전륜)", "제동", "SET", 38500, 25, null, active = true),
        Item("BRK-FLU-DOT4-1L", "브레이크 액 DOT4 1L", "제동", "EA", 6500, 35, null, active = true),
        Item("BAT-12V-60", "배터리 12V 60Ah", "전장", "EA", 95000, 15, null, active = true),
        Item("OIL-FLT-001", "오일필터", "엔진/필터", "EA", 3200, 80, null, active = true),
        Item("AIR-FLT-002", "에어필터", "엔진/필터", "EA", 4500, 60, null, active = true),
        Item("WPR-BLD-24", "와이퍼 블레이드 24인치", "외장·기타", "EA", 12000, 40, null, active = true),
        Item("WSH-FLU-2L", "워셔액 2L", "외장·기타", "EA", 4500, 50, null, active = true),
        Item("BRK-DSC-FR-001", "브레이크 디스크 (전륜)", "제동", "EA", 68000, 10, null, active = true),
    )

    /** 다른 목업 저장소가 부품 정보를 볼 때 쓴다. 서버에서는 재고 서비스가 부품 서비스에 묻는 일이다. */
    fun find(sku: String): Item? = items.firstOrNull { it.sku == sku }

    override suspend fun lookup(code: String): Item {
        delay(FAKE_DELAY_MILLIS)
        val value = code.trim()
        return items.firstOrNull { it.sku == value }
            ?: items.firstOrNull { it.barcode == value }
            ?: throw ApiException(404, ErrorCode.ITEM_NOT_FOUND, "부품을 찾을 수 없습니다.")
    }

    override suspend fun searchItems(keyword: String, page: Int, size: Int): Page<Item> {
        delay(FAKE_DELAY_MILLIS)
        val word = keyword.trim()
        val matched = items
            .filter { it.active }
            .filter { word.isEmpty() || it.sku.contains(word, ignoreCase = true) || it.name.contains(word, ignoreCase = true) }
            .sortedBy { it.sku }
        return Page(
            content = matched.drop(page * size).take(size),
            page = page,
            size = size,
            totalElements = matched.size.toLong(),
            totalPages = (matched.size + size - 1) / size,
        )
    }

    private companion object {
        const val FAKE_DELAY_MILLIS = 300L
    }
}
