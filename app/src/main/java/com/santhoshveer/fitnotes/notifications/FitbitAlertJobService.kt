package com.santhoshveer.fitnotes.notifications

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class FitbitAlertJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val noteId = params.extras.getLong(NoteReminderScheduler.EXTRA_NOTE_ID, -1L)
        if (noteId <= 0L) {
            return false
        }

        val jobId = params.jobId
        val job = serviceScope.launch {
            try {
                FitbitAlertDelivery.deliverNoteAlert(applicationContext, noteId)
            } finally {
                activeJobs.remove(jobId)
                jobFinished(params, false)
            }
        }
        activeJobs[jobId] = job
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        activeJobs.remove(params.jobId)?.cancel()
        return false
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID_BASE = 50000

        fun schedule(context: Context, noteId: Long): Boolean {
            if (noteId <= 0L) return false
            val appContext = context.applicationContext
            val scheduler = appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return false
            val component = ComponentName(appContext, FitbitAlertJobService::class.java)
            val jobId = JOB_ID_BASE + (noteId % 20000L).toInt()
            val extras = PersistableBundle().apply {
                putLong(NoteReminderScheduler.EXTRA_NOTE_ID, noteId)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val expeditedScheduled = runCatching {
                    val expeditedJob = JobInfo.Builder(jobId, component)
                        .setExtras(extras)
                        .setExpedited(true)
                        .build()
                    scheduler.schedule(expeditedJob) == JobScheduler.RESULT_SUCCESS
                }.getOrDefault(false)
                if (expeditedScheduled) {
                    return true
                }
            }

            return runCatching {
                val immediateJob = JobInfo.Builder(jobId, component)
                    .setExtras(extras)
                    .setOverrideDeadline(0L)
                    .build()
                scheduler.schedule(immediateJob) == JobScheduler.RESULT_SUCCESS
            }.getOrDefault(false)
        }
    }
}
