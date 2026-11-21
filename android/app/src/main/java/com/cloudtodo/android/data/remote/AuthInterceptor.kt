package com.cloudtodo.android.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * 为所有请求附加 Authorization: Bearer <token>。
 * token 提供方由 ServiceLocator 注入（登录/登出后立即生效）。
 */
class AuthInterceptor(private val tokenProvider: () -> String?) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()
        val request = if (token.isNullOrBlank()) {
            chain.request()
        } else {
            chain.request().newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        }
        return chain.proceed(request)
    }
}
