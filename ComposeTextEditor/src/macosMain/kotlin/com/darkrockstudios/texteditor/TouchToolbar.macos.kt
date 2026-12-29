package com.darkrockstudios.texteditor

/** Compose Multiplatform's macOS window has no text toolbar. */
internal actual fun hasNativeTextToolbar(): Boolean = false

internal actual fun pointerMenuIsTextToolbar(): Boolean = false
