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
 * 토큰을 바꾸는 일(로그인, 재발급, 로그아웃)은 한 번에 하나씩만 한다. 그래서 재발급하는 동안 로그아웃하거나
 * 다른 계정으로 로그인하면, 늦게 끝난 재발급([replace], [clearIfCurrent])은 새 세션을 건드리지 못한다.
 */
abstract class TokenStore {

    private val lock = Mutex()

    private val _tokens = MutableStateFlow<AuthTokens?>(null)

    /** 지금 토큰. 로그인 전이거나 세션이 끝났으면 null. 요청마다 읽으므로 기기 저장소가 아니라 메모리 값이다. */
    val tokens: StateFlow<AuthTokens?> = _tokens.asStateFlow()

    @Volatile
    private var _session: TokenSession? = null

    /** 지금 세션. 요청에 토큰을 붙일 때와 재발급할 때 쓴다. [tokens]와 함께 바뀐다. */
    val session: TokenSession?
        get() = _session

    private var nextSessionId = 1L

    /** 지금 토큰을 기기에도 저장하고 있으면 true(로그인 상태 유지). 재발급한 토큰도 같은 방식으로 저장한다. */
    @Volatile
    var keepLoggedIn: Boolean = false
        private set

    /** 앱을 다시 켰을 때 기기에 저장해 둔 토큰을 [tokens]로 올린다. 없으면 null. */
    suspend fun restore(): AuthTokens? = lock.withLock {
        val restored = read()
        setSession(restored?.let(::newSession))
        keepLoggedIn = restored != null
        restored
    }

    /**
     * [keepLoggedIn]이 false면 메모리에만 두고 기기의 토큰은 지운다. 그러면 앱을 다시 켤 때 로그인부터 한다.
     * 기기에 쓰지 못하면(저장 공간 부족 등) 이번 실행에서만 쓰고, 다음 실행에서는 로그인부터 한다.
     */
    suspend fun save(tokens: AuthTokens, keepLoggedIn: Boolean) {
        lock.withLock { startLocked(tokens, keepLoggedIn) }
    }

    /**
     * [sessionId] 세션이 아직 지금 세션일 때만 새로 로그인한 토큰을 저장하고 새 세션 번호를 돌려준다.
     * 그 사이 로그아웃했거나 다른 계정으로 로그인했으면 아무것도 하지 않고 null.
     * 비밀번호 변경 뒤 재로그인처럼 화면이 닫혀도 끝까지 하는 로그인에 쓴다.
     */
    suspend fun saveIfSession(sessionId: Long, tokens: AuthTokens, keepLoggedIn: Boolean): Long? =
        lock.withLock {
            if (_session?.id != sessionId) return null
            startLocked(tokens, keepLoggedIn).id
        }

    /** [sessionId] 세션이 아직 지금 세션일 때만 지우고 true. */
    suspend fun clearIfSession(sessionId: Long): Boolean =
        lock.withLock {
            if (_session?.id != sessionId) return false
            clearLocked()
            true
        }

    /**
     * 재발급한 토큰으로 바꾼다. 재발급을 시작한 [expected] 세션이 아직 지금 세션일 때만 바꾸고 true를 돌려준다.
     * 그 사이 로그아웃했거나 다시 로그인했으면 아무것도 하지 않고 false.
     */
    suspend fun replace(expected: TokenSession, tokens: AuthTokens): Boolean =
        lock.withLock {
            if (_session != expected) return false
            setSession(expected.copy(tokens = tokens))
            if (keepLoggedIn) keepLoggedIn = write(tokens)
            true
        }

    /** refresh 토큰까지 거절됐을 때 부른다. [expected] 세션이 아직 지금 세션일 때만 지운다. */
    suspend fun clearIfCurrent(expected: TokenSession) {
        lock.withLock {
            if (_session == expected) clearLocked()
        }
    }

    /**
     * 기기에서 먼저 지우고 메모리를 비운다. 메모리를 먼저 비우면 로그아웃으로 보고 스플래시가 세션 복원을 시작하는데,
     * 그때 아직 지워지지 않은 기기의 토큰을 다시 읽을 수 있다. 기기에서 지우지 못해도 메모리는 비운다.
     */
    suspend fun clear() {
        lock.withLock { clearLocked() }
    }

    private suspend fun clearLocked() {
        try {
            write(null)
        } finally {
            setSession(null)
            keepLoggedIn = false
        }
    }

    /** 로그인할 때마다 새 세션이다. */
    private suspend fun startLocked(tokens: AuthTokens, keepLoggedIn: Boolean): TokenSession {
        val session = newSession(tokens)
        setSession(session)
        val written = write(if (keepLoggedIn) tokens else null)
        this.keepLoggedIn = keepLoggedIn && written
        return session
    }

    private fun newSession(tokens: AuthTokens) = TokenSession(nextSessionId++, tokens)

    private fun setSession(session: TokenSession?) {
        _session = session
        _tokens.value = session?.tokens
    }

    /** 기기에 저장해 둔 토큰. 없거나 읽지 못하면 null. */
    protected abstract suspend fun read(): AuthTokens?

    /** 기기에 저장한다. null이면 지운다. 쓰지 못하면 false. */
    protected abstract suspend fun write(tokens: AuthTokens?): Boolean
}
