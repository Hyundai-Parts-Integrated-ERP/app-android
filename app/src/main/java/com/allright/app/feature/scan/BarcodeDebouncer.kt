package com.allright.app.feature.scan

/**
 * 카메라가 같은 바코드를 계속 읽을 때 한 번만 넘긴다(화면 정의서 "반복 인식 1초 디바운스").
 * 카메라는 바코드가 보이는 동안 1초에 여러 번 결과를 주므로, 같은 바코드가 [windowMillis] 넘게 보이지 않다가
 * 다시 보이거나 다른 바코드가 보일 때만 새로 읽은 것으로 본다.
 * 조회가 실패해도 같은 바코드를 비추고 있는 동안에는 다시 조회하지 않아 서버를 반복해서 부르지 않는다.
 */
internal class BarcodeDebouncer(private val windowMillis: Long = DEFAULT_WINDOW_MILLIS) {

    private var lastCode: String? = null
    private var lastSeenAt: Long = 0L

    /**
     * 카메라가 [code]를 읽을 때마다 부른다. 새로 읽은 것이면 true.
     * 넘기지 않는 동안에도(조회 중 등) 불러야 "계속 보이는 중"을 알 수 있다.
     */
    fun accept(code: String, nowMillis: Long): Boolean {
        val isNew = code != lastCode || nowMillis - lastSeenAt >= windowMillis
        lastCode = code
        lastSeenAt = nowMillis
        return isNew
    }

    private companion object {
        const val DEFAULT_WINDOW_MILLIS = 1_000L
    }
}
