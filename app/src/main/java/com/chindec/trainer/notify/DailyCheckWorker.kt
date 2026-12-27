package com.chindec.trainer.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chindec.trainer.ChindecApp
import kotlinx.coroutines.CancellationException

class DailyCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? ChindecApp ?: return Result.success()
        try {
            DailyCheck.run(app, app.container)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing to retry: tomorrow's check runs anyway.
        }
        return Result.success()
    }
}
