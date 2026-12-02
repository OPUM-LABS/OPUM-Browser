package ch.opumlabs.opumbrowser.main

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import ch.opumlabs.opumbrowser.main.MainUri.NumItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

object MainUriDoc {
    @JvmStatic
    fun createNumbered(context: Context?, uri: Uri?, numItem: NumItem?): String? {
        val uriCreateDocument: Uri?
        if (context == null || uri == null || numItem == null) {
            return null
        }
        try {
            if (numItem.digits > 20) {
                uriCreateDocument = DocumentsContract.createDocument(
                    context.contentResolver,
                    uri,
                    "vnd.android.document/directory",
                    numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                )
            } else {
                uriCreateDocument = DocumentsContract.createDocument(
                    context.contentResolver,
                    uri,
                    "vnd.android.document/directory",
                    numItem.prefix + numItem.counter + numItem.ext
                )
            }
            if (uriCreateDocument != null) {
                return uriCreateDocument.toString()
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUriDoc.createNumbered", e)
        }
        val digits = numItem.digits
        if (digits > 20) {
            return null
        }
        numItem.counter++
        numItem.digits = digits + 1
        return createNumbered(context, uri, numItem)
    }

    @JvmStatic
    fun findChild(context: Context?, input: String?, nameList: String?): String? {
        var uri: Uri? = null
        if (context != null && !input.isNullOrEmpty()) {
            try {
                var parse = Uri.parse(input)
                if (parse != null) {
                    try {
                        val uriCreateDocument = DocumentsContract.createDocument(
                            context.contentResolver,
                            parse,
                            "vnd.android.document/directory",
                            (nameList as String)
                        )
                        if (uriCreateDocument != null) {
                            return uriCreateDocument.toString()
                        }
                    } catch (_: Exception) {
                        uri = parse
                        parse = uri
                    }
                    return createNumbered(context, parse, MainUri.splitNumber(nameList))
                }
            } catch (e: Exception) {
                AppLog.skipped("MainUriDoc.findChild", e)
            }
        }
        return null
    }

    @JvmStatic
    fun createIn(context: Context?, uri: Uri?, dirPath: String?, name: String?, numItem: NumItem?): UriItem? {
        var uri = uri
        if (context == null || uri == null || numItem == null) {
            return null
        }
        if (name != null) {
            try {
                if (numItem.digits > 20) {
                    uri = DocumentsContract.createDocument(
                        context.contentResolver,
                        uri,
                        name,
                        numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                    )
                } else {
                    uri = DocumentsContract.createDocument(
                        context.contentResolver,
                        uri,
                        name,
                        numItem.prefix + numItem.counter + numItem.ext
                    )
                }
                if (uri != null) {
                    return uriItemFor(context, uri, dirPath, true)
                }
            } catch (e: Exception) {
                AppLog.skipped("MainUriDoc.createIn", e)
            }
        }
        val digits = numItem.digits
        if (digits > 20) {
            return null
        }
        numItem.counter++
        numItem.digits = digits + 1
        return createIn(context, uri, dirPath, name, numItem)
    }

    @JvmStatic
    fun uriItemFor(context: Context?, uri: Uri?, dirPath: String?, isDir: Boolean): UriItem? {
        if (context == null || uri == null) {
            return null
        }
        try {
            val uriItem = UriItem()
            uriItem.uri = uri
            uriItem.uriString = uri.toString()
            if (!dirPath.isNullOrEmpty()) {
                uriItem.dirPath = dirPath
                uriItem.dirName = MainUri.treeDisplayPath(context, dirPath)
            }
            val documentFile = DocumentFile.fromSingleUri(context, uri) ?: return null
            uriItem.name = documentFile.name
            if (isDir) {
                uriItem.time = System.currentTimeMillis()
                return uriItem
            }
            uriItem.time = documentFile.lastModified()
            val fileSize = documentFile.length()
            uriItem.size = fileSize
            if (fileSize == 0L) {
                uriItem.size = MainUri.fileSize(context, uriItem.uriString)
            }
            return uriItem
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun renameNumbered(context: Context?, uri: Uri?, numItem: NumItem?): UriItem? {
        var uri = uri
        if (context == null || uri == null || numItem == null) {
            return null
        }
        try {
            if (numItem.digits > 20) {
                uri = DocumentsContract.renameDocument(
                    context.contentResolver,
                    uri,
                    numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                )
            } else {
                uri = DocumentsContract.renameDocument(
                    context.contentResolver,
                    uri,
                    numItem.prefix + numItem.counter + numItem.ext
                )
            }
            if (uri != null) {
                return uriItemFor(context, uri, null, false)
            }
        } catch (e: Exception) {
            AppLog.skipped("MainUriDoc.renameNumbered", e)
        }
        val digits = numItem.digits
        if (digits > 20) {
            return null
        }
        numItem.counter++
        numItem.digits = digits + 1
        return renameNumbered(context, uri, numItem)
    }
}
