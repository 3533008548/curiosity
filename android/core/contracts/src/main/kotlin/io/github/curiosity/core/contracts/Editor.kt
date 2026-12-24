package io.github.curiosity.core.contracts

import io.github.curiosity.core.model.Conversation
import io.github.curiosity.core.model.Reply
import io.github.curiosity.core.model.Selection

interface Conversations {
    suspend fun read(selection: Selection): Conversation?
    suspend fun save(selection: Selection, value: Conversation)
}

fun interface EditorGateway {
    suspend fun ask(selection: Selection, thread: Conversation, onText: (String) -> Unit): Reply
}

class EditorFailure(val reason: String) : Exception(reason)

interface Archive {
    suspend fun export(): ByteArray
    suspend fun restore(bytes: ByteArray)
    suspend fun check(): Boolean
}
