package ch.opumlabs.opumbrowser.list

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.PathSettings
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import ch.opumlabs.opumbrowser.data.DataAlbum
import ch.opumlabs.opumbrowser.data.DataCmp
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.data.DataUtil
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

class ListScan(var context: Context?, mode: Int, var allTypes: Boolean, var listener: ListScanListener) {
    var mode: Int = 0
    private var scanJob: Job? = null
    private val scope = ownerScope()

    interface ListScanListener {
        fun onScanned()

        fun onScanFailed()
    }

    /** Scans the storage for the files of [mode] and stores them in the list data (background). */
    private fun scanFiles(scope: CoroutineScope) {
        val mode = mode
        val context = context ?: return
        val tree =
            if (mode == 1) PathSettings.scanAlbum.value else if (mode == 2) PathSettings.scanPdf.value else if (mode == 3) PathSettings.scanZip.value else null
        if (tree.isNullOrEmpty()) {
            return
        }
        var cursor: Cursor? = null
        try {
            val treeUri = Uri.parse(tree)
            cursor = context.contentResolver.query(
                DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri,
                    DocumentsContract.getTreeDocumentId(treeUri)
                ),
                arrayOf<String?>("document_id", "_display_name", "last_modified", "_size"),
                null,
                null,
                null
            )
            if (cursor != null && cursor.moveToFirst()) {
                val idCol = cursor.getColumnIndex("document_id")
                val nameCol = cursor.getColumnIndex("_display_name")
                val timeCol = cursor.getColumnIndex("last_modified")
                val sizeCol = cursor.getColumnIndex("_size")
                // The Downloads provider lists entries whose file is gone; check those.
                val downloads =
                    tree == "content://com.android.providers.downloads.documents/tree/downloads/document/downloads"
                val albumSize = DataAlbum.instance(context).pathCount()
                val pdfSize = DataPdf.instance(context).pathCount()
                val cmpSize = DataCmp.instance(context).pathCount()
                var albumSeen = 0
                var pdfSeen = 0
                var cmpSeen = 0
                var dirLoaded = false
                var dirName: String? = null
                do {
                    if (!scope.isActive) {
                        break
                    }
                    val name = cursor.getString(nameCol)
                    if (name.isNullOrEmpty()) {
                        continue
                    }
                    val type = DataUtil.fileKind(name)
                    val wanted =
                        if (allTypes) (type == 1 || type == 2 || type == 3) else type == mode
                    if (!wanted) {
                        continue
                    }
                    val size = cursor.getLong(sizeCol)
                    if (size == 0L) {
                        continue
                    }
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(
                        treeUri,
                        cursor.getString(idCol)
                    )
                    if (docUri == null) {
                        continue
                    }
                    val uri = docUri.toString()
                    if (uri.isNullOrEmpty()) {
                        continue
                    }
                    // Skip entries already in the list (only checked while fewer matches than its size were found).
                    if (mode == 1 && albumSeen < albumSize) {
                        if (DataAlbum.instance(context).hasPath(uri)) {
                            albumSeen++
                            continue
                        }
                    } else if (mode == 2 && pdfSeen < pdfSize) {
                        if (DataPdf.instance(context).hasPath(uri)) {
                            pdfSeen++
                            continue
                        }
                    } else if (mode == 3 && cmpSeen < cmpSize) {
                        if (DataCmp.instance(context).hasPath(uri)) {
                            cmpSeen++
                            continue
                        }
                    }
                    if (downloads) {
                        var exists = false
                        try {
                            exists = DocumentFile.fromSingleUri(context, docUri)?.isFile() == true
                        } catch (e: Exception) {
                            AppLog.skipped("ListScan.scanFiles", e)
                        }
                        if (!exists) {
                            continue
                        }
                    }
                    if (!dirLoaded) {
                        dirName = MainUri.treeDisplayPath(context, tree)
                        dirLoaded = true
                    }
                    val item = UriItem()
                    item.type = type
                    item.dirPath = tree
                    item.dirName = dirName
                    item.uriString = uri
                    item.name = name
                    item.time = cursor.getLong(timeCol)
                    item.size = size
                    if (mode == 1) {
                        DataAlbum.instance(context).addUri(item)
                    } else if (mode == 2) {
                        DataPdf.instance(context).addUri(item)
                    } else if (mode == 3) {
                        DataCmp.instance(context).addUri(item)
                    }
                } while (cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("ListScan.scanFiles", e)
        }
        cursor?.close()
    }

    /** Starts the scan; [listener] hears onScanned, or onScanFailed when a started scan is cancelled. */
    fun start() {
        cancel()
        var began = false
        scanJob = scope.launch {
            try {
                offMain(context, "ListScan.scan") {
                    began = true
                    scanFiles(this)
                }
            } catch (e: CancellationException) {
                if (began) listener.onScanFailed()
                throw e
            }
            listener.onScanned()
        }
    }

    /** Stops a running scan. */
    fun cancel() {
        scanJob?.cancel()
        scanJob = null
    }

    init {
        this.mode = mode
    }
}
