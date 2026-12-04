package ch.opumlabs.opumbrowser.watch

import android.app.job.JobParameters
import android.app.job.JobService
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background

/** The background run of the page watcher: every watched page that is due, one after another. */
class PageWatchJob : JobService() {
    @Volatile private var stopped = false

    override fun onStartJob(params: JobParameters): Boolean {
        stopped = false
        val app = applicationContext
        Background.run(app) {
            try {
                // one run at a time (the periodic job and the "soon" one can start together): the second one reads
                // the pages after the first is done and finds them checked
                synchronized(PageWatchCheck.lock) {
                    val now = System.currentTimeMillis()
                    val metered = PageWatchCheck.metered(app)
                    for (item in PageWatch.all(app)) {
                        if (stopped) break
                        if (!PageWatchText.due(item, now) || (item.wifiOnly && metered)) continue
                        PageWatchCheck.check(app, item)
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("PageWatchJob.onStartJob", e)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        stopped = true
        // the periodic job comes again anyway; a cut-off first check is tried again
        return params.jobId == PageWatch.JOB_SOON
    }
}
