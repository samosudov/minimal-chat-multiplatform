package com.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Button
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private val timeFmt: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Chat MVP") {
        App()
    }
}

@Composable
fun App() {
    val baseUrl = remember { "http://127.0.0.1:8000" }
    val clientId = remember { UUID.randomUUID().toString() }
    var lastSeenId by remember { mutableLongStateOf(0L) }
    val messages = remember { mutableStateListOf<MessageDto>() }
    var input by remember { mutableStateOf("") }
    var online by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val httpClient = remember {
        HttpClient(CIO) {
            install(ContentNegotiation) {
                json(
                    kotlinx.serialization.json.Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    },
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { httpClient.close() }
    }

    LaunchedEffect(baseUrl, httpClient) {
        while (isActive) {
            val result = fetchMessagesAfter(httpClient, baseUrl, lastSeenId)
            if (result.isSuccess) {
                online = true
                val batch = result.getOrNull().orEmpty()
                if (batch.isNotEmpty()) {
                    val maxId = batch.maxOf { it.id }
                    for (m in batch) {
                        messages.add(m)
                    }
                    lastSeenId = maxOf(lastSeenId, maxId)
                }
            } else {
                online = false
            }
            delay(1200)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun send() {
        val t = input.trim()
        if (t.isEmpty()) return
        scope.launch {
            val r = postMessage(httpClient, baseUrl, clientId, t)
            if (r.isSuccess) {
                input = ""
            }
        }
    }

    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Server: $baseUrl | clientId: ${clientId.take(8)}… | " +
                    if (online) "online" else "offline",
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(messages, key = { it.id }) { m ->
                    val tsLabel = timeFmt.format(Instant.ofEpochMilli(m.ts))
                    Text("[#$tsLabel] ${m.clientId.take(8)}… ${m.text}")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown &&
                                e.key == Key.Enter &&
                                !e.isShiftPressed
                            ) {
                                send()
                                true
                            } else {
                                false
                            }
                        },
                    singleLine = true,
                    label = { Text("Message") },
                )
                Button(onClick = { send() }) {
                    Text("Send")
                }
            }
        }
    }
}
