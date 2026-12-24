package io.github.curiosity.core.contracts

import io.github.curiosity.core.model.Action
import io.github.curiosity.core.model.CardRef
import io.github.curiosity.core.model.Issue
import io.github.curiosity.core.model.Progress

interface ReadingStore {
    /** Restore the entire offline issue but only expose the card on screen. */
    suspend fun open(): Issue

    /** Commit the cursor, per-card state and corresponding event together. */
    suspend fun save(ref: CardRef, progress: Progress, action: Action)
}
