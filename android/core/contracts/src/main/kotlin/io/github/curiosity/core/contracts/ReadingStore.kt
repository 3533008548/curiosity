package io.github.curiosity.core.contracts

import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Progress
import io.github.curiosity.core.model.Reading

interface ReadingStore {
    /** Open the bundled revision, restore its progress and record one exposure. */
    suspend fun open(): Reading

    /** Commit progress and the corresponding user action atomically. */
    suspend fun save(ref: CardRef, progress: Progress, action: Action)
}
