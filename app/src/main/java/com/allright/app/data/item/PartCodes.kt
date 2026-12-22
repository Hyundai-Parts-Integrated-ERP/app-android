package com.allright.app.data.item

import com.allright.app.core.model.Item
import com.allright.app.core.network.ApiException
import com.allright.app.core.network.ErrorCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 입력한 부품 코드를 서버 형식으로 바꾼다(화면 정의서 M-SCAN-IN 수동 입력 "대소문자 구분 없음 · 하이픈 자동").
 * 부품 코드는 모두 대문자라 대문자로 바꾸고, 띄어쓰기는 하이픈으로 바꾼다. 하이픈이 겹치거나 앞뒤에 남으면 정리한다.
 * 입력 칸은 [displayPartCode]로 같은 모양을 보여 주기만 하고, 찾을 때 이 함수로 바꾼다.
 *
 * 예: "brk pad rr 001" → "BRK-PAD-RR-001"
 */
fun formatPartCode(value: String): String =
    value.trim()
        .uppercase(Locale.ROOT)
        .replace(WHITESPACE, "-")
        .replace(REPEATED_HYPHEN, "-")
        .trim('-')

/**
 * 입력 칸에 보여 줄 모양.
 *
 * @property text 보여 줄 글자
 * @property hyphenBefore 하이픈을 넣은 자리. 입력한 글자의 위치이고, 그 글자 앞에 하이픈이 보인다.
 */
data class PartCodeDisplay(val text: String, val hyphenBefore: List<Int>)

/**
 * 입력하는 동안 입력 칸에 보여 줄 모양. 입력값 자체를 바꾸면 키보드 입력과 엇갈려 글자가 빠질 수 있어서 보이는 모양만 바꾼다.
 * 대문자로, 띄어쓰기는 하이픈으로 한 글자씩 바꾼다.
 *
 * 하이픈 없이 입력하는 중이면([partCodes]에서) 하이픈을 뺀 코드가 입력으로 시작하는 부품들을 보고,
 * 그 부품들이 모두 하이픈을 두는 자리에만 하이픈을 넣는다. 하이픈 자리는 부품마다 달라 목록 없이는 정할 수 없다.
 * 예: "brkpad" → "BRK-PAD" (BRK-PAD-FR-001, BRK-PAD-RR-001이 모두 BRK 뒤와 PAD 뒤에 하이픈)
 * 마지막 글자 뒤에는 넣지 않는다(다음 글자를 치기 전에는 어느 부품인지 모른다). 하이픈·띄어쓰기를 직접 넣었거나
 * 숫자만(바코드) 입력했거나 맞는 부품이 없으면 그대로 보여 준다.
 */
fun displayPartCode(input: String, partCodes: List<String>): PartCodeDisplay {
    val shown = input.map { if (it.isWhitespace()) '-' else it.uppercaseChar() }.joinToString("")
    if (shown.isEmpty() || '-' in shown || shown.all { it.isDigit() }) return PartCodeDisplay(shown, emptyList())
    val candidates = partCodes.filter { it.replace("-", "").startsWith(shown) }
    if (candidates.isEmpty()) return PartCodeDisplay(shown, emptyList())

    val hyphens = candidates
        .map { it.hyphenPositions() }
        .reduce { common, positions -> common intersect positions }
        .filter { it in 1 until shown.length }
        .sorted()
    val text = buildString {
        shown.forEachIndexed { index, char ->
            if (index in hyphens) append('-')
            append(char)
        }
    }
    return PartCodeDisplay(text, hyphens)
}

/** 하이픈 앞 글자 수들. 예: "BRK-PAD-RR-001" → {3, 6, 8} */
private fun String.hyphenPositions(): Set<Int> {
    val positions = mutableSetOf<Int>()
    var count = 0
    for (char in this) {
        if (char == '-') positions += count else count++
    }
    return positions
}

/**
 * 스캔하거나 입력한 코드로 부품을 찾는다. 서버 조회([ItemRepository.lookup])는 바코드·부품 코드가 정확히 같아야 한다.
 *
 * 1. 원문 그대로 찾는다(앞뒤 공백만 뺀다). 카메라로 읽은 바코드·QR은 대소문자나 하이픈이 의미가 있을 수 있고,
 *    서버가 바코드를 부품 코드보다 먼저 보는 순서도 그대로 지킨다.
 * 2. 못 찾았으면 [formatPartCode] 형식(대문자, 띄어쓰기는 하이픈)으로 찾는다. 하이픈을 빼고 입력했으면("BRKPADRR001")
 *    받아 둔 [partCodes]에서 하이픈을 뺀 코드가 같은 부품 코드로 찾는다.
 * 3. 그래도 못 찾았으면 사용 중인 부품 목록을 새로 받아 하이픈을 뺀 코드가 같은 부품 코드로 찾는다(받아 둔 목록이 오래됐을 수 있다).
 *
 * 숫자만 있으면 바코드라 2·3을 하지 않는다. 사용 중지 부품은 목록에 없어서 하이픈을 넣어 입력해야 찾는다.
 *
 * @throws ApiException 못 찾으면 처음 조회의 ITEM_NOT_FOUND, 연결 실패 등은 그대로 던진다.
 */
suspend fun ItemRepository.lookupPartCode(input: String, partCodes: List<String> = emptyList()): Item {
    val raw = input.trim()
    val notFound = try {
        return lookup(raw)
    } catch (e: ApiException) {
        if (e.code != ErrorCode.ITEM_NOT_FOUND) throw e
        e
    }
    val code = formatPartCode(raw)
    if (code.isEmpty() || code.all { it.isDigit() }) throw notFound

    val target = partCodes.matchWithoutHyphens(code) ?: code
    if (target != raw) lookupOrNull(target)?.let { return it }

    val fresh = activeItems().map { it.sku }.matchWithoutHyphens(code)
    if (fresh == null || fresh == raw || fresh == target) throw notFound
    return lookupOrNull(fresh) ?: throw notFound
}

/** 없으면(ITEM_NOT_FOUND) null. 연결 실패 등은 그대로 던진다. */
private suspend fun ItemRepository.lookupOrNull(code: String): Item? =
    try {
        lookup(code)
    } catch (e: ApiException) {
        if (e.code != ErrorCode.ITEM_NOT_FOUND) throw e
        null
    }

/** 사용 중인 부품의 부품 코드. 부품은 수십 종이라 한 페이지(100개)면 대부분 끝난다. */
suspend fun ItemRepository.activePartCodes(): List<String> = activeItems().map { it.sku }

private suspend fun ItemRepository.activeItems(): List<Item> {
    val items = mutableListOf<Item>()
    var page = 0
    do {
        val result = searchItems(keyword = "", page = page, size = ITEM_PAGE_SIZE)
        items += result.content
        page++
    } while (result.hasNext && page < MAX_ITEM_PAGES)
    return items
}

/** 하이픈을 뺀 모양이 [code]와 같은 부품 코드가 딱 하나면 돌려준다. 숫자만(바코드)이거나 둘 이상이면 null이다. */
private fun List<String>.matchWithoutHyphens(code: String): String? {
    if (code.all { it.isDigit() }) return null
    val compact = code.replace("-", "")
    return filter { it.replace("-", "") == compact }.singleOrNull()
}

/**
 * 수동 입력 창이 하이픈을 넣어 보여 주고 찾는 데 쓰는 부품 코드 목록([displayPartCode], [lookupPartCode]).
 * 입력 창을 처음 열 때 한 번 받는다. 받지 못하면 빈 목록으로 두고(하이픈은 찾을 때 맞춘다) 다음에 창을 열 때 다시 받는다.
 */
class PartCodeCatalog(private val itemRepository: ItemRepository) {
    private val _codes = MutableStateFlow<List<String>>(emptyList())
    val codes: StateFlow<List<String>> = _codes.asStateFlow()

    private var loadJob: Job? = null

    /** [scope]는 화면(ViewModel)의 범위다. 화면이 닫히면 받던 것도 멈춘다. */
    fun load(scope: CoroutineScope) {
        if (_codes.value.isNotEmpty() || loadJob?.isActive == true) return
        loadJob = scope.launch {
            try {
                _codes.value = itemRepository.activePartCodes()
            } catch (e: ApiException) {
                // 목록이 없어도 입력과 찾기는 된다. 하이픈만 찾을 때 맞춘다.
            }
        }
    }
}

private val WHITESPACE = Regex("\\s+")
private val REPEATED_HYPHEN = Regex("-{2,}")

/** 서버 부품 목록의 한 번 최대 크기 */
private const val ITEM_PAGE_SIZE = 100

/** 부품 목록을 끝없이 넘기지 않게 막는 한도(1,000종) */
private const val MAX_ITEM_PAGES = 10
