package com.allright.app.core.network.auth

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException

/**
 * 401을 받으면 refresh 토큰으로 새 토큰을 받아 같은 요청을 한 번 더 보낸다. OkHttp가 401 응답마다 부른다.
 *
 * - 여러 요청이 동시에 401을 받아도 재발급은 한 번만 한다. 먼저 들어온 요청이 재발급하는 동안 나머지는 기다렸다가
 *   새 토큰으로 다시 보낸다.
 * - 서버는 재발급할 때 refresh 토큰도 바꿔 준다. 새 refresh 토큰을 저장하지 않으면 다음 재발급이 실패한다.
 *   기기에 저장할지는 로그인할 때 고른 "로그인 상태 유지"를 따른다.
 * - refresh 토큰까지 거절되면(401) 토큰을 지운다. 그러면 [TokenStore.tokens]가 null이 되어 로그인 화면으로 간다.
 * - 요청을 보낸 뒤 로그아웃했거나 다른 계정으로 로그인했으면, 그 요청은 다시 보내지 않고 새 세션도 건드리지 않는다.
 */
class TokenAuthenticator(
    private val tokenStore: TokenStore,
    private val refreshApi: TokenRefreshApi,
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val request = response.request
        // 로그인 실패(비밀번호 틀림)나, 새 토큰으로 다시 보낸 요청이 또 거절되면 그대로 401을 돌려준다.
        if (request.isTokenFree() || response.priorResponse != null) return null
        val sent = request.tag(TokenSession::class.java) ?: return null

        synchronized(lock) {
            val current = tokenStore.session ?: return null
            // 그 사이 로그아웃했다가 다시 로그인했으면 이전 세션의 요청이라 새 사용자의 토큰으로 보내지 않는다.
            if (current.id != sent.id) return null
            // 기다리는 동안 다른 요청이 이미 재발급했으면 그 토큰으로 다시 보낸다.
            if (current.tokens != sent.tokens) return request.withSession(current)
            val refreshed = refresh(current) ?: return null
            return request.withSession(refreshed)
        }
    }

    /**
     * 새 토큰을 받아 [session]의 토큰을 바꾼다. 서버에 닿지 못했거나, 서버 오류이거나, 응답 본문을 읽지 못하거나,
     * 그 사이 세션이 바뀌었으면 토큰은 그대로 두고 null을 돌려준다. 그러면 원래 요청은 401로 끝난다.
     */
    private fun refresh(session: TokenSession): TokenSession? {
        val response = try {
            refreshApi.refresh(RefreshRequest(session.tokens.refreshToken)).execute()
        } catch (e: IOException) {
            return null
        } catch (e: SerializationException) {
            // 여기서 예외가 나가면 OkHttp 작업 스레드에서 앱이 종료될 수 있다.
            return null
        }
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            if (response.code() == HTTP_UNAUTHORIZED) runBlocking { tokenStore.clearIfCurrent(session) }
            return null
        }
        val tokens = AuthTokens(body.accessToken, body.refreshToken)
        val replaced = runBlocking { tokenStore.replace(session, tokens) }
        return if (replaced) session.copy(tokens = tokens) else null
    }

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
    }
}
