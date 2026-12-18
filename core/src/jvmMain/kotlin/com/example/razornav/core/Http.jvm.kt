package com.example.razornav.core

import io.ktor.client.engine.*
import io.ktor.client.engine.okhttp.*

internal actual fun httpEngine(): HttpClientEngineFactory<*> = OkHttp
