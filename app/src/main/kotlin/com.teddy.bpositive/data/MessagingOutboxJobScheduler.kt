package com.teddy.bpositive.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/** Schedules durable outbox retries even when the Activity is no longer running. */
object MessagingOutboxJobScheduler {
    private const val TAG = "TeddyMessageOutbox"
    private const val JOB_ID = 731204

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return
        val job = JobInfo.Builder(
            JOB_ID,
            ComponentName(context, MessagingOutboxJobService::class.java)
        )
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setBackoffCriteria(30_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build()
        val result = scheduler.schedule(job)
        if (result != JobScheduler.RESULT_SUCCESS) {
            Log.w(TAG, "Could not schedule the persistent message outbox job.")
        }
    }
}

/** Runs pending chat sends under the last authenticated account when connectivity returns. */
class MessagingOutboxJobService : JobService() {
    @Volatile
    private var activeCompletion: AtomicBoolean? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val session = SupabaseSessionManager.load(applicationContext)
        val userId = session?.userId
        if (session == null || userId.isNullOrBlank()) {
            return false
        }

        val completion = AtomicBoolean(false)
        activeCompletion = completion
        MessagingRepository.syncPendingMessages(applicationContext, session) {
            val stillPending = runCatching {
                MessagingLocalStore.pendingMessages(applicationContext, userId).isNotEmpty()
            }.getOrDefault(true)
            if (completion.compareAndSet(false, true)) {
                jobFinished(params, stillPending)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        activeCompletion?.set(true)
        return true
    }
}
