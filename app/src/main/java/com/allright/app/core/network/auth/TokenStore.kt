package com.allright.app.core.network.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 로그인 토큰 보관. 메모리 값([tokens])을 먼저 바꾸고, "로그인 상태 유지"를 골랐으면 기기에도 저장해
 * 앱을 다시 켜도 남게 한다. 기기에 쓰고 읽는 방법만 하위 클래스가 정한다.
 *
 * 토큰을 바꾸는 일(로그인, 재발급, 로그아웃)은 한 번에 하나씩만 한다.
 */
abstract class TokenStore {

    private val lock = Mutex()

    private val _tokens = MutableStateFlow<AuthTokens?>(null)

    /** 지금 토큰. 로그인 전이거나 세션이 끝났으면 null. 요청마다 읽으므로 기기 저장소가 아니라 메모리 값이다. */
    val tokens: StateFlow<AuthTokens?> = _tokens.asStateFlow()

    /** 지금 토큰을 기기에도 저장하고 있으면 true(로그인 상태 유지). 재발급한 토큰도 같은 방식으로 저장한다. */
    @Volatile
    var keepLoggedIn: Boolean = false
        private set

    /** 앱을 다시 켰을 때 기기에 저장해 둔 토큰을 [tokens]로 올린다. 없으면 null. */
    suspend fun restore(): AuthTokens? = lock.withLock {
        val restored = read()
        _tokens.value = restored
        keepLoggedIn = restored != null
        restored
    }

    /**
     * [keepLoggedIn]이 false면 메모리에만 두고 기기의 토큰은 지운다. 그러면 앱을 다시 켤 때 로그인부터 한다.
     * 기기에 쓰지 못하면(저장 공간 부족 등) 이번 실행에서만 쓰고, 다음 실행에서는 로그인부터 한다.
     */
    suspend fun save(tokens: AuthTokens, keepLoggedIn: Boolean) {
        lock.withLock {
            _tokens.value = tokens
            val written = write(if (keepLoggedIn) tokens else null)
            this.keepLoggedIn = keepLoggedIn && written
        }
    }

    /**
     * 기기에서 먼저 지우고 메모리를 비운다. 메모리를 먼저 비우면 로그아웃으로 보고 스플래시가 세션 복원을 시작하는데,
     * 그때 아직 지워지지 않은 기기의 토큰을 다시 읽을 수 있다. 기기에서 지우지 못해도 메모리는 비운다.
     */
    suspend fun clear() {
        lock.withLock {
            try {
                write(null)
            } finally {
                _tokens.value = null
                keepLoggedIn = false
            }
        }
    }

    /** 기기에 저장해 둔 토큰. 없거나 읽지 못하면 null. */
    protected abstract suspend fun read(): AuthTokens?

    /** 기기에 저장한다. null이면 지운다. 쓰지 못하면 false. */
    protected abstract suspend fun write(tokens: AuthTokens?): Boolean
}
