package com.allright.app.data.inventory

import com.allright.app.core.model.Page
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.WorkLogEntry
import java.time.LocalDate

/** 내 작업 이력 조회. 실패하면 [ApiException]을 던진다. */
interface WorkLogRepository {

    /**
     * `GET /api/v1/inventory/stock-movements/me`. 서버가 로그인한 사람이 처리한 자기 지점 이력만 최신순으로 준다.
     * [keyword]는 부품 코드 부분 일치다(서버가 부품명 검색을 아직 지원하지 않음).
     * [types]가 비어 있으면 모든 종류다. [from]~[to]는 양 끝 날을 포함하고 최대 365일이며, 넘으면 PERIOD_TOO_LONG이다. [page]는 0부터 센다.
     */
    suspend fun getMyWorkLogs(
        keyword: String,
        types: Set<StockMovementType>,
        from: LocalDate,
        to: LocalDate,
        page: Int,
        size: Int,
    ): Page<WorkLogEntry>
}
