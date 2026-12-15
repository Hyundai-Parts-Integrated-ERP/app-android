package com.allright.app.data.inventory

import com.allright.app.core.model.Page
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.network.apiCall
import com.allright.app.core.network.toPage
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 서버의 내 작업 이력을 읽는 [WorkLogRepository].
 * 처리한 사람과 지점으로 거르는 일은 서버가 로그인한 사람의 사번과 소속으로 한다.
 */
@Singleton
class RemoteWorkLogRepository @Inject constructor(
    private val api: InventoryApi,
) : WorkLogRepository {

    override suspend fun getMyWorkLogs(
        keyword: String,
        types: Set<StockMovementType>,
        from: LocalDate,
        to: LocalDate,
        page: Int,
        size: Int,
    ): Page<WorkLogEntry> = apiCall {
        api.getMyMovements(
            keyword = keyword.trim().ifEmpty { null },
            types = types.sorted(),
            from = from,
            to = to,
            page = page,
            size = size,
        ).toPage { it.toWorkLogEntry() }
    }
}
