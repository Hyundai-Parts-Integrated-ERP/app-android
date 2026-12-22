package com.allright.app.feature.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import com.allright.app.data.item.ItemRepository
import com.allright.app.data.item.PartCodeCatalog
import com.allright.app.data.item.lookupPartCode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 재고 검색의 부품 스캔 화면 상태.
 *
 * @property code 직접 입력한 부품 코드나 카메라로 읽은 바코드
 * @property foundSku 찾은 부품 코드. 화면이 재고 상세로 넘기고 닫는다.
 */
data class PartScanUiState(
    val isCodeInputOpen: Boolean = false,
    val code: String = "",
    val codeError: String? = null,
    val isLookingUp: Boolean = false,
    val foundSku: String? = null,
)

/**
 * 재고 검색에서 바코드로 부품을 찾는다.
 * 재고 검색어는 바코드 숫자를 찾지 못해서, 부품 조회 API로 부품 코드를 받아 재고 상세를 연다.
 * 사용이 중지된 부품도 상세에서 "비활성"으로 보여 주므로 막지 않는다.
 */
@HiltViewModel
class PartScanViewModel @Inject constructor(
    private val itemRepository: ItemRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PartScanUiState())
    val uiState: StateFlow<PartScanUiState> = _uiState.asStateFlow()

    /** 수동 입력 창이 하이픈을 넣어 보여 주는 데 쓰는 부품 코드. 창을 처음 열 때 받는다. */
    private val partCodeCatalog = PartCodeCatalog(itemRepository)
    val partCodes: StateFlow<List<String>> = partCodeCatalog.codes

    /** 진행 중인 부품 조회. 입력 창을 닫으면 취소해서 늦게 끝난 결과가 화면을 닫지 못하게 한다. */
    private var lookupJob: Job? = null

    fun onCodeInputClick() {
        partCodeCatalog.load(viewModelScope)
        _uiState.update { it.copy(isCodeInputOpen = true, codeError = null) }
    }

    /** 코드 입력 창의 "취소". 찾는 중이던 조회도 멈춘다. */
    fun onCodeInputDismiss() {
        lookupJob?.cancel()
        lookupJob = null
        _uiState.update { it.copy(isCodeInputOpen = false, code = "", codeError = null, isLookingUp = false) }
    }

    fun onCodeChange(value: String) {
        _uiState.update { it.copy(code = value.take(MAX_CODE_LENGTH), codeError = null) }
    }

    /** 카메라가 바코드를 읽으면 입력한 코드처럼 찾는다. 찾는 중이거나 입력 창이 열려 있거나 이미 찾았으면 넘긴다. */
    fun onBarcodeScanned(code: String) {
        val state = _uiState.value
        if (state.isCodeInputOpen || state.isLookingUp || state.foundSku != null) return
        _uiState.update { it.copy(code = code.take(MAX_CODE_LENGTH), codeError = null) }
        onCodeSubmit()
    }

    fun onCodeSubmit() {
        val state = _uiState.value
        val code = state.code.trim()
        if (state.isLookingUp || state.foundSku != null) return
        if (code.isEmpty()) {
            _uiState.update { it.copy(codeError = MESSAGE_CODE_REQUIRED) }
            return
        }
        _uiState.update { it.copy(isLookingUp = true, codeError = null) }

        lookupJob = viewModelScope.launch {
            try {
                val item = itemRepository.lookupPartCode(code, partCodes.value)
                _uiState.update { it.copy(isLookingUp = false, foundSku = item.sku) }
            } catch (e: ApiException) {
                val error = when (e.code) {
                    ErrorCode.ITEM_NOT_FOUND -> MESSAGE_ITEM_NOT_FOUND
                    ErrorCode.NETWORK_ERROR -> MESSAGE_NETWORK
                    else -> MESSAGE_UNKNOWN
                }
                _uiState.update { it.copy(isLookingUp = false, codeError = error) }
            }
        }
    }

    private companion object {
        const val MAX_CODE_LENGTH = 50

        // 출고 스캔과 같은 문구
        const val MESSAGE_CODE_REQUIRED = "부품 코드를 입력해 주세요"
        const val MESSAGE_ITEM_NOT_FOUND = "등록되지 않은 부품입니다. 코드를 다시 확인해 주세요"
        const val MESSAGE_NETWORK = "서버에 연결할 수 없습니다. 네트워크를 확인해 주세요"
        const val MESSAGE_UNKNOWN = "일시적인 오류가 발생했습니다. 문제가 계속되면 관리자에게 문의해 주세요."
    }
}
