package com.pmg.smsforwarder

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/** Retry path only: used when the instant send from SmsReceiver failed for ONE endpoint because of network/server trouble. */
class SendWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val p = Prefs(applicationContext)
        val from = inputData.getString("from") ?: return Result.failure()
        val msg = inputData.getString("message") ?: return Result.failure()
        val epId = inputData.getString("endpointId") ?: "default"

        // Endpoint may have been deleted/disabled since the SMS arrived
        val ep = p.endpoints.firstOrNull { it.id == epId } ?: return Result.failure()
        if (!ep.enabled || ep.url.isBlank()) return Result.failure()

        val code = Http.post(ep.url, ep.secret, from, msg)
        p.last = "${Prefs.now()}  ($from) -> [${ep.name}] HTTP $code (retry)"
        p.addLog("retry send ($from) -> [${ep.name}] HTTP $code")
        return when {
            code in 200..299 -> Result.success()
            code == -1 || code == 401 || code == 403 -> Result.failure() // config problem, don't loop
            else -> Result.retry()                                      // network/server error, retry later
        }
    }
}
