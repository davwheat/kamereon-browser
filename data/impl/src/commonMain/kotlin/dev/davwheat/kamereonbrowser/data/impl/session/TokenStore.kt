package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.providers.api.StoredSession

/** Keeps the signed-in session on the device, protected by the platform's key store. */
public interface TokenStore {
    /** Returns `null`, and forgets the stored value, when there's no session or it can't be read. */
    public suspend fun load(): StoredSession?

    public suspend fun save(session: StoredSession)

    public suspend fun clear()
}
