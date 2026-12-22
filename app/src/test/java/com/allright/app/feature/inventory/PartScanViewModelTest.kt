package com.allright.app.feature.inventory

import com.allright.app.data.item.FakeItemRepository
import com.allright.app.testing.DisconnectedItems
import com.allright.app.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PartScanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var viewModel = PartScanViewModel(FakeItemRepository())

    private val state get() = viewModel.uiState.value

    /** 코드 입력 창을 열고 [code]를 넣어 찾는다. */
    private fun TestScope.findByCode(code: String) {
        viewModel.onCodeInputClick()
        viewModel.onCodeChange(code)
        viewModel.onCodeSubmit()
        advanceUntilIdle()
    }

    @Test
    fun `카메라로 바코드를 읽으면 그 부품 코드를 넘긴다`() = runTest {
        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()

        assertEquals("BRK-PAD-RR-001", state.foundSku)
        assertFalse(state.isLookingUp)
    }

    @Test
    fun `수동 입력한 부품 코드로도 찾는다`() = runTest {
        findByCode("ENG-OIL-5W30-1L")

        assertEquals("ENG-OIL-5W30-1L", state.foundSku)
    }

    @Test
    fun `사용이 중지된 부품도 상세에서 보도록 넘긴다`() = runTest {
        findByCode("OIL-FLT-OLD-01")

        assertEquals("OIL-FLT-OLD-01", state.foundSku)
    }

    @Test
    fun `없는 부품이면 안내를 남기고 다시 스캔할 수 있다`() = runTest {
        viewModel.onBarcodeScanned("2000000009999")
        advanceUntilIdle()

        assertNull(state.foundSku)
        assertEquals("등록되지 않은 부품입니다. 코드를 다시 확인해 주세요", state.codeError)

        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()

        assertEquals("BRK-PAD-RR-001", state.foundSku)
        assertNull(state.codeError)
    }

    @Test
    fun `서버에 연결하지 못하면 연결 안내를 남긴다`() = runTest {
        viewModel = PartScanViewModel(DisconnectedItems())

        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()

        assertNull(state.foundSku)
        assertEquals("서버에 연결할 수 없습니다. 네트워크를 확인해 주세요", state.codeError)
    }

    @Test
    fun `코드를 비워 두고 찾으면 입력 안내를 보여 준다`() = runTest {
        findByCode("  ")

        assertNull(state.foundSku)
        assertEquals("부품 코드를 입력해 주세요", state.codeError)
    }

    @Test
    fun `부품을 찾은 뒤에 읽은 바코드는 넘긴다`() = runTest {
        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()
        viewModel.onBarcodeScanned("2000000000015")
        advanceUntilIdle()

        assertEquals("BRK-PAD-RR-001", state.foundSku)
    }

    @Test
    fun `입력 창이 열려 있으면 카메라로 읽은 바코드는 넘긴다`() = runTest {
        viewModel.onCodeInputClick()
        viewModel.onBarcodeScanned("2000000000022")
        advanceUntilIdle()

        assertNull(state.foundSku)
        assertEquals("", state.code)
    }

    @Test
    fun `수동 입력은 소문자와 띄어쓰기, 하이픈 없이 넣어도 찾는다`() = runTest {
        findByCode("brk pad rr 001")
        assertEquals("BRK-PAD-RR-001", state.foundSku)

        viewModel = PartScanViewModel(FakeItemRepository())
        findByCode("brkpadrr001")
        assertEquals("BRK-PAD-RR-001", state.foundSku)
    }

    @Test
    fun `수동 입력 창을 열면 하이픈 표시에 쓸 부품 코드를 한 번 받는다`() = runTest {
        viewModel.onCodeInputClick()
        advanceUntilIdle()

        assertTrue("BRK-PAD-RR-001" in viewModel.partCodes.value)
    }
}
