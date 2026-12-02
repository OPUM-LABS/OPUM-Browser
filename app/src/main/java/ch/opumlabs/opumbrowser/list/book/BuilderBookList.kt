package ch.opumlabs.opumbrowser.list.book

import android.content.Context
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import ch.opumlabs.opumbrowser.list.ListTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Base of the book lists that load through [BookListBuilder] with their [spec] (filters, user rules, scripts): load,
 * search and "load and mark a path" all run the builder in the background; [cancel] stops a running load.
 */
abstract class BuilderBookList(private val spec: BookListBuilder.Spec, private val tag: String) : ListTask() {
    var appContext: Context? = null
    var taskListener: ListTaskListener? = null
    var searching: Boolean = false
    var searchText: String? = null
    private var loadJob: Job? = null
    private val scope = ownerScope()

    override fun cancel() {
        loadJob?.cancel()
        loadJob = null
    }

    override fun load(scan: Boolean, deepScan: Boolean, reload: Boolean) {
        startLoad(null)
    }

    override fun search(query: String?) {
        searching = true
        searchText = query
        startLoad(null)
    }

    override fun loadFolder(path: String?, force: Boolean, findCurrent: Boolean) {
        startLoad(path)
    }

    override fun endSearch() {
        searching = false
        searchText = null
    }

    /** Builds the list (marking [highlight] when given) and hands it to [taskListener]; a cancelled load ends with onStart. */
    private fun startLoad(highlight: String?) {
        cancel()
        val context = appContext
        val search = searching
        val query = searchText
        taskListener?.onDone()
        var began = false
        loadJob = scope.launch {
            val builder = try {
                offMain(context, tag) {
                    began = true
                    BookListBuilder(this, context, search, query, highlight, spec).also { it.build(taskListener) }
                }
            } catch (e: CancellationException) {
                if (began) taskListener?.onStart()
                throw e
            }
            val config = ListTaskConfig()
            config.groups = builder.groups
            config.items = builder.items
            config.markedIndex = builder.highlightIndex
            taskListener?.onConfig(config)
        }
    }
}
