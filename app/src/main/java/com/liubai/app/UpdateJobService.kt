package com.liubai.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/** 后台兜底：每 6 小时在 Wi-Fi 下检查一次更新。 */
class UpdateJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (!Updater.auto(this)) return false
        Updater.run(applicationContext, false) { jobFinished(params, false) }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID = 7301
        private const val PERIOD_MS = 6L * 60 * 60 * 1000

        fun schedule(c: Context, on: Boolean) {
            runCatching {
                val scheduler = c.getSystemService(JobScheduler::class.java)
                if (!on) {
                    scheduler.cancel(JOB_ID)
                } else if (scheduler.getPendingJob(JOB_ID) == null) {
                    scheduler.schedule(
                        JobInfo.Builder(JOB_ID, ComponentName(c, UpdateJobService::class.java))
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                            .setPeriodic(PERIOD_MS)
                            .setPersisted(true)
                            .build())
                }
            }
        }
    }
}
