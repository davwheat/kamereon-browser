package dev.davwheat.kamereonbrowser.providers.api

import dev.davwheat.kamereonbrowser.data.model.Brand

/** Lets a backend ask the owner for the car's PIN through whatever screen is showing. */
public interface PinPrompter {
    /** Returns the PIN, or null when the owner cancels. */
    public suspend fun requestPin(brand: Brand, attemptsLeft: Int?, previousAttemptWrong: Boolean): String?

    /**
     * Tells the owner that the app stopped asking, because one more wrong PIN would lock it. Returns true when the
     * owner, warned of that, chooses to try once more.
     */
    public suspend fun reportStopped(brand: Brand, attemptsLeft: Int?): Boolean
}
