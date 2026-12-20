package com.dtvg.glass.official

suspend fun awaitFrame() {
    androidx.compose.runtime.withFrameNanos { }
}
