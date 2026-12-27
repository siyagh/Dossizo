package com.siyagh.dossizo.ads

data class AdHistory(
    val completedOperations: Int = 0,
    val operationsSinceAd: Int = 0,
    val lastAdAt: Long = 0,
    val adsToday: Int = 0,
    val day: Long = 0,
)

/** Règles de fréquence, indépendantes du SDK publicitaire. */
object AdPolicy {
    const val OPERATIONS_PER_AD = 2
    const val MIN_INTERVAL_MS = 3 * 60_000L
    const val MAX_PER_DAY = 4

    fun onOperationCompleted(history: AdHistory) = history.copy(
        completedOperations = history.completedOperations + 1,
        operationsSinceAd = history.operationsSinceAd + 1,
    )

    fun onAdShown(history: AdHistory, now: Long, today: Long) = history.copy(
        operationsSinceAd = 0,
        lastAdAt = now,
        adsToday = adsOn(history, today) + 1,
        day = today,
    )

    fun canShow(history: AdHistory, now: Long, today: Long): Boolean =
        history.completedOperations > 1 &&
            history.operationsSinceAd >= OPERATIONS_PER_AD &&
            adsOn(history, today) < MAX_PER_DAY &&
            (history.lastAdAt == 0L || now - history.lastAdAt >= MIN_INTERVAL_MS)

    /** Vrai si la fin de l'opération en cours pourrait autoriser une publicité : inutile d'en charger une sinon. */
    fun shouldPreload(history: AdHistory, now: Long, today: Long): Boolean =
        canShow(onOperationCompleted(history), now + MIN_INTERVAL_MS, today)

    /**
     * Si l'horloge a été reculée, la date de la dernière publicité est dans le futur :
     * on la ramène à maintenant pour que l'attente reprenne normalement.
     */
    fun repairClock(history: AdHistory, now: Long): AdHistory =
        if (history.lastAdAt > now) history.copy(lastAdAt = now) else history

    private fun adsOn(history: AdHistory, today: Long) = if (history.day == today) history.adsToday else 0
}
