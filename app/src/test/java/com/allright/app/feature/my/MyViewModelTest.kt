package com.allright.app.feature.my

import com.allright.app.core.model.ClientType
import com.allright.app.core.model.LoginHistory
import com.allright.app.core.model.MovementSource
import com.allright.app.core.model.MyProfile
import com.allright.app.core.model.Page
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.UserRole
import com.allright.app.core.model.WorkLogEntry
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.inventory.WorkLogRepository
import com.allright.app.data.user.ProfileRepository
import com.allright.app.testing.FakeStockAndOrders
import com.allright.app.testing.MainDispatcherRule
import com.allright.app.testing.StubAuthRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class MyViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** 2026-12-16 (수) 14:00 (서울) */
    private val clock = Clock.fixed(Instant.parse("2026-12-16T05:00:00Z"), ZoneId.of("Asia/Seoul"))

    private val profiles = ScriptedProfileRepository()
    private val workLogs = ScriptedWorkLogRepository()

    /** 출고하면 재고 변경 알림이 나가는 목업 재고 */
    private val fakes = FakeStockAndOrders()
    private lateinit var viewModel: MyViewModel
    private val state get() = viewModel.uiState.value

    private fun createViewModel() {
        viewModel = MyViewModel(StubAuthRepository(), profiles, workLogs, fakes.inventory, clock)
    }

    @Test
    fun `로그인 때 받은 정보로 먼저 보여 주고 내 정보를 받으면 직책과 마지막 변경일을 더한다`() = runTest {
        profiles.profile = null
        createViewModel()

        assertEquals("정민수", state.name)
        assertEquals("지점 직원", state.roleLabel)
        assertEquals("사번 BR002", state.employeeText)
        assertEquals("서울 강남지점 · WH-BR-001", state.tenancyText)
        // 내 정보를 못 받으면 모르는 값은 "-"로 쓴다(화면 정의서 M-MY).
        assertEquals("마지막 변경: -", state.passwordChangedText)

        profiles.profile = PROFILE
        viewModel.onResume()
        viewModel.onResume()

        assertEquals("사번 BR002 · 정비사", state.employeeText)
        // 서버 시각(UTC 12/9 23:30)은 기기 시간대(서울 12/10)로 쓴다.
        assertEquals("마지막 변경: 2026-12-10", state.passwordChangedText)
    }

    @Test
    fun `최근 작업은 1년 동안의 입고·출고 5건을 부른다`() = runTest {
        workLogs.page = page(receipt(1, "2026-12-16T14:02+09:00"), outbound(2, "2026-12-15T10:15+09:00"))

        createViewModel()

        val call = workLogs.calls.single()
        assertEquals(LocalDate.of(2025, 12, 17), call.from)
        assertEquals(LocalDate.of(2026, 12, 16), call.to)
        assertEquals(setOf(StockMovementType.INBOUND, StockMovementType.OUTBOUND), call.types)
        assertEquals(5, call.size)
        val items = (state.recentWork as RecentWorkState.Success).items
        assertEquals(listOf("발주 도착 입고 · BAT-12V-60", "출고 · 수리 · BRK-PAD-RR-001"), items.map { it.description })
        assertEquals(listOf("+10 EA", "-4 SET"), items.map { it.quantityText })
        assertEquals(listOf("오늘 14:02", "어제 10:15"), items.map { it.timeText })
    }

    @Test
    fun `내 정보를 못 받으면 오류를 보여 주고 다시 시도하면 다시 받는다`() = runTest {
        profiles.profile = null
        createViewModel()
        assertTrue(state.isProfileError)

        profiles.profile = PROFILE
        viewModel.onProfileRetry()

        assertFalse(state.isProfileError)
        assertEquals("마지막 변경: 2026-12-10", state.passwordChangedText)
        assertEquals(2, profiles.profileCalls)
    }

    @Test
    fun `당겨서 새로고침하면 내 정보와 최근 작업을 다시 받는다`() = runTest {
        createViewModel()
        val workCalls = workLogs.calls.size

        viewModel.onRefresh()

        assertFalse(state.isRefreshing)
        assertEquals(2, profiles.profileCalls)
        assertEquals(workCalls + 1, workLogs.calls.size)
        // 새로고침 중에도 지금 목록은 그대로 둔다(로딩 표시로 바꾸지 않는다).
        assertTrue(state.recentWork is RecentWorkState.Success)
    }

    @Test
    fun `최근 작업을 못 받으면 실패를 보여 주고 다시 시도하면 다시 부른다`() = runTest {
        workLogs.page = null
        createViewModel()
        assertEquals(RecentWorkState.Error, state.recentWork)

        workLogs.page = page()
        viewModel.onRecentWorkRetry()

        assertEquals(RecentWorkState.Success(emptyList()), state.recentWork)
        assertEquals(2, workLogs.calls.size)
    }

    @Test
    fun `처음 보일 때는 다시 부르지 않고 다른 화면에서 돌아오면 내 정보만 다시 받는다`() = runTest {
        createViewModel()

        viewModel.onResume()
        assertEquals(1, profiles.profileCalls)

        viewModel.onResume()
        assertEquals(2, profiles.profileCalls)
        assertEquals(1, workLogs.calls.size)
    }

    @Test
    fun `재고가 바뀌면 최근 작업을 다시 부른다`() = runTest {
        createViewModel()

        fakes.inventory.increaseByReceipt(emptyList())
        advanceUntilIdle()

        assertEquals(2, workLogs.calls.size)
    }

    @Test
    fun `최근 로그인 기록은 시트를 열 때 불러오고 닫으면 지운다`() = runTest {
        createViewModel()
        assertNull(state.loginHistory)
        assertEquals(0, profiles.historyCalls)

        viewModel.onLoginHistoryClick()

        val items = (state.loginHistory as LoginHistoryState.Success).items
        assertEquals(listOf("모바일 앱", "Chrome / macOS"), items.map { it.device })
        assertEquals(listOf("앱", "웹"), items.map { it.clientLabel })
        assertEquals(listOf("오늘 09:14 · 서울 강남지점", "어제 18:02 · 서울 강남지점"), items.map { it.caption })

        viewModel.onLoginHistoryDismiss()

        assertNull(state.loginHistory)
    }

    @Test
    fun `로그인 기록을 못 받으면 시트에 실패를 보여 주고 다시 시도하면 다시 부른다`() = runTest {
        profiles.histories = null
        createViewModel()
        viewModel.onLoginHistoryClick()
        assertEquals(LoginHistoryState.Error, state.loginHistory)

        profiles.histories = emptyList()
        viewModel.onLoginHistoryRetry()

        assertEquals(LoginHistoryState.Success(emptyList()), state.loginHistory)
        assertEquals(2, profiles.historyCalls)
    }

    @Test
    fun `로그아웃은 확인 창을 먼저 연다`() = runTest {
        createViewModel()

        viewModel.onLogoutClick()
        assertTrue(state.isLogoutDialogOpen)

        viewModel.onLogoutDismiss()
        assertFalse(state.isLogoutDialogOpen)
    }

    @Test
    fun `역할은 화면에 쓰는 말로 보여 준다`() {
        assertEquals("지점장", UserRole.BRANCH_MANAGER.label)
        assertEquals("본사 직원", UserRole.HQ_STAFF.label)
    }

    /** [profile]·[histories]가 null이면 실패한다. */
    private class ScriptedProfileRepository : ProfileRepository {
        var profile: MyProfile? = PROFILE
        var histories: List<LoginHistory>? = HISTORIES
        var profileCalls = 0
        var historyCalls = 0

        override suspend fun getMyProfile(): MyProfile {
            profileCalls++
            return profile ?: throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
        }

        override suspend fun getLoginHistories(): List<LoginHistory> {
            historyCalls++
            return histories ?: throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
        }
    }

    /** 부른 조건을 남기고 [page]를 돌려준다. null이면 실패한다. */
    private class ScriptedWorkLogRepository : WorkLogRepository {
        data class Call(val types: Set<StockMovementType>, val from: LocalDate, val to: LocalDate, val size: Int)

        val calls = mutableListOf<Call>()
        var page: Page<WorkLogEntry>? = page()

        override suspend fun getMyWorkLogs(
            keyword: String,
            types: Set<StockMovementType>,
            from: LocalDate,
            to: LocalDate,
            page: Int,
            size: Int,
        ): Page<WorkLogEntry> {
            calls += Call(types, from, to, size)
            return this.page ?: throw ApiException(503, ErrorCode.SERVICE_UNAVAILABLE, "오류")
        }
    }

    private companion object {
        val PROFILE = MyProfile(
            employeeNumber = "BR002",
            name = "정민수",
            role = UserRole.BRANCH_STAFF,
            tenancyCode = "WH-BR-001",
            tenancyName = "서울 강남지점",
            position = "정비사",
            passwordChangedAt = OffsetDateTime.parse("2026-12-09T23:30:00Z"),
        )

        val HISTORIES = listOf(
            LoginHistory(OffsetDateTime.parse("2026-12-16T09:14+09:00"), ClientType.APP, "모바일 앱", "서울 강남지점"),
            LoginHistory(OffsetDateTime.parse("2026-12-15T18:02+09:00"), ClientType.WEB, "Chrome / macOS", "서울 강남지점"),
        )

        fun page(vararg entries: WorkLogEntry) = Page(
            content = entries.toList(),
            page = 0,
            size = 5,
            totalElements = entries.size.toLong(),
            totalPages = 1,
        )

        fun receipt(id: Long, time: String) = WorkLogEntry(
            id = id,
            occurredAt = OffsetDateTime.parse(time),
            type = StockMovementType.INBOUND,
            quantity = 10,
            sku = "BAT-12V-60",
            itemName = "배터리 12V 60Ah",
            unit = "EA",
            warehouseName = "서울 강남지점",
            source = MovementSource.SALES_ORDER,
            sourceNo = "SO-2026-0002",
            usageReason = null,
            memo = null,
        )

        fun outbound(id: Long, time: String) = WorkLogEntry(
            id = id,
            occurredAt = OffsetDateTime.parse(time),
            type = StockMovementType.OUTBOUND,
            quantity = -4,
            sku = "BRK-PAD-RR-001",
            itemName = "브레이크 패드 (후륜)",
            unit = "SET",
            warehouseName = "서울 강남지점",
            source = MovementSource.FIELD_OUTBOUND,
            sourceNo = "FO-2026-0002",
            usageReason = UsageReason.REPAIR,
            memo = null,
        )
    }
}
