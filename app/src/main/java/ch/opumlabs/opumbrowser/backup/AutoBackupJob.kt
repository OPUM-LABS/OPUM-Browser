package ch.opumlabs.opumbrowser.backup

import android.app.job.JobParameters
import android.app.job.JobService
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background

/** The background run of the automatic backup ([AutoBackup.run]); a cut-off run is tried again. */
class AutoBackupJob : JobService() {
    @Volatile private var stopped = false

    override fun onStartJob(params: JobParameters): Boolean {
        stopped = false
        val app = applicationContext
        Background.run(app) {
            try {
                AutoBackup.run(app) { stopped }
            } catch (e: Exception) {
                AppLog.skipped("AutoBackupJob.onStartJob", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        stopped = true
        return true
    }
}
