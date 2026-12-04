package com.queststore.data

import com.queststore.BuildConfig
import java.net.HttpURLConnection
import java.net.URL

/** Ошибка HTTP со статусом (4xx не повторяем). */
class HttpException(val code: Int, message: String) : java.io.IOException(message)

object Http {
    fun open(url: String, token: String?): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "QuestStore/${BuildConfig.VERSION_NAME}")
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
}
