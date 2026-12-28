package com.whatsgo2.app.push

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private const val JOB_ID = 4102
private const val FIRST_DELAY_MILLIS = 4_000L
private const val BACKOFF_MILLIS = 10_000L
private const val MAX_ATTEMPTS = 5
private const val PREFS = "whatsgo2_push_retry"
private const val ATTEMPTS = "attempts"

internal object PushRetry {
    private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun schedule(context: Context) {
        if (!PushSetup.isEnabled(context) || scheduler(context).getPendingJob(JOB_ID) != null) return
        prefs(context).edit().putInt(ATTEMPTS, 0).apply()
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, PushRetryJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(FIRST_DELAY_MILLIS)
            .setBackoffCriteria(BACKOFF_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build()
        scheduler(context).schedule(job)
        PushLog.write(context, "fetch retry scheduled")
    }

    fun cancel(context: Context) = scheduler(context).cancel(JOB_ID)

    fun countAttempt(context: Context): Int {
        val attempt = prefs(context).getInt(ATTEMPTS, 0) + 1
        prefs(context).edit().putInt(ATTEMPTS, attempt).apply()
        return attempt
    }

    fun hasAttemptsLeft(attempt: Int) = attempt < MAX_ATTEMPTS
}

class PushRetryJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = applicationContext
        if (!PushSetup.isEnabled(app)) return false
        val attempt = PushRetry.countAttempt(app)
        work = scope.launch {
            val fetched = PushFetch.fetch(app, "")
            jobFinished(params, !fetched && PushRetry.hasAttemptsLeft(attempt))
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }
}
