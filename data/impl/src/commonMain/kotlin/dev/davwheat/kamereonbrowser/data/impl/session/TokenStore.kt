package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.providers.api.StoredSession

/** Keeps every signed-in account's session on the device, protected by the platform's key store. */
public interface TokenStore {
    /** Returns every stored session, or none, and forgets the stored value, when there's none or it can't be read. */
    public suspend fun load(): List<StoredSession>

    /** Replaces everything stored with [sessions]. No sessions removes the stored value. */
    public suspend fun save(sessions: List<StoredSession>)
}
