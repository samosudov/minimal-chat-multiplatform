package com.chat

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

@Serializable
data class MessageDto(
    val id: Long,
    val ts: Long,
    val clientId: String,
    val text: String,
)

@Serializable
data class MessagesResponseDto(
    val messages: List<MessageDto>,
)

@Serializable
data class PostMessageRequest(
    val clientId: String,
    val text: String,
)

@Serializable
data class PostMessageResponseDto(
    val ok: Boolean = true,
)

suspend fun fetchMessagesAfter(
    client: HttpClient,
    baseUrl: String,
    afterId: Long,
): Result<List<MessageDto>> {
    return try {
        val response = client.get("$baseUrl/messages") {
            parameter("afterId", afterId)
        }
        if (response.status == HttpStatusCode.OK) {
            val body = response.body<MessagesResponseDto>()
            Result.success(body.messages)
        } else {
            Result.failure(IllegalStateException("GET /messages failed: ${response.status} ${response.bodyAsText()}"))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun postMessage(
    client: HttpClient,
    baseUrl: String,
    clientId: String,
    text: String,
): Result<Unit> {
    return try {
        val response = client.post("$baseUrl/messages") {
            contentType(ContentType.Application.Json)
            setBody(PostMessageRequest(clientId, text))
        }
        if (response.status == HttpStatusCode.OK) {
            val body = response.body<PostMessageResponseDto>()
            if (body.ok) Result.success(Unit) else Result.failure(IllegalStateException("ok=false"))
        } else {
            Result.failure(IllegalStateException("POST /messages failed: ${response.status} ${response.bodyAsText()}"))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
