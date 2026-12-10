package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.dialog.DialogBackupLoad.DbItem
import ch.opumlabs.opumbrowser.dialog.DialogBackupLoad.Companion.fillValues
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.compress.headerList
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ImageSettings
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import java.util.ArrayList
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.VpnService
import ch.opumlabs.opumbrowser.compress.CompressUtilZip
import ch.opumlabs.opumbrowser.compress.CompressUtilZip2
import ch.opumlabs.opumbrowser.db.DbUtil.deleteWhere
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd
import ch.opumlabs.opumbrowser.db.book.DbBookAds
import ch.opumlabs.opumbrowser.db.book.DbBookAgent
import ch.opumlabs.opumbrowser.db.book.DbBookBlock
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookHistory
import ch.opumlabs.opumbrowser.db.book.DbBookIcon
import ch.opumlabs.opumbrowser.db.book.DbBookJava
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookLocale
import ch.opumlabs.opumbrowser.db.book.DbBookMemo
import ch.opumlabs.opumbrowser.db.book.DbBookOver
import ch.opumlabs.opumbrowser.db.book.DbBookPass
import ch.opumlabs.opumbrowser.db.book.DbBookPop
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookRecent
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.db.book.DbBookSearch
import ch.opumlabs.opumbrowser.db.book.DbBookTab
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld
import ch.opumlabs.opumbrowser.db.book.DbBookTabOld.Companion.readTabs
import ch.opumlabs.opumbrowser.db.book.DbBookTmem
import ch.opumlabs.opumbrowser.db.book.DbBookTrans
import ch.opumlabs.opumbrowser.db.book.DbBookUser
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.db.book.DbRecentLang
import ch.opumlabs.opumbrowser.db.book.DbTabState
import ch.opumlabs.opumbrowser.db.book.DbTabThumb
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil.legacyBackupKey
import ch.opumlabs.opumbrowser.main.StreamUtil.openFileOutput
import ch.opumlabs.opumbrowser.main.FileNames.copyFile
import ch.opumlabs.opumbrowser.main.FileNames.deleteRecursive
import ch.opumlabs.opumbrowser.pref.PrefImage
import ch.opumlabs.opumbrowser.pref.PrefMain
import ch.opumlabs.opumbrowser.pref.PrefPdf
import ch.opumlabs.opumbrowser.pref.PrefRead
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.pref.PrefSet.putString
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.pref.PrefTts
import ch.opumlabs.opumbrowser.pref.PrefWeb
import ch.opumlabs.opumbrowser.pref.PrefZone
import ch.opumlabs.opumbrowser.pref.PrefZone.Companion.load
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.main.Md5FileNameGenerator
import net.lingala.zip4j.model.FileHeader
import java.io.File
import java.io.OutputStream
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

// Backup restore file steps of [DialogBackupLoad]: legacy unzip, database rows, settings lines and copied files.

@Throws(Throwable::class)
fun DialogBackupLoad.unzipLegacy(keyVersion: Int): Boolean {
    var headers: List<FileHeader?>?
    val context: Context = appContext ?: return false
    var outputStream: OutputStream? = null
    val compressUtilZip = CompressUtilZip(context, zipPath, null)
    compressUtilZip.charsetName = MainConst.defaultCharset
    // A decrypted password backup holds a plain zip; zip4j ignores the archive password for plain entries,
    // and restoring needs the zip4j path, which is only taken with a password set.
    compressUtilZip.password = legacyBackupKey(keyVersion)
    if (!compressUtilZip.open() || compressUtilZip.entryTotal == 0) {
        return false
    }
    val unpackDir = this.unpackDir.orEmpty().ifEmpty { "${zipPath}2" }
    this.unpackDir = unpackDir
    val file = File(unpackDir)
    FileNames.deleteRecursive(file)
    if (!file.mkdirs()) {
        return false
    }
    val zip: CompressUtilZip2? = compressUtilZip.zip2
    if (compressUtilZip.path.isNullOrEmpty() || zip == null) return false
    val zipFile = zip.openZip ?: return false
    try {
        headers = zipFile.headerList()
    } catch (_: Exception) {
        headers = null
    }
    if (headers.isNullOrEmpty()) {
        return false
    }
    var found = false
    for (fileHeader in headers) {
        if (fileHeader != null) {
            try {
                if (!fileHeader.isDirectory) {
                    // an entry named "../…" must not land outside the unpack folder (2026-12-10)
                    val target = File(unpackDir, fileHeader.fileName ?: "")
                    if (!FileNames.isInside(file, target)) {
                        AppLog.skipped("DialogBackupLoad.unzipLegacy", IllegalArgumentException("outside: " + fileHeader.fileName))
                        continue
                    }
                    val zipInputStream = zip.openZip?.getInputStream(fileHeader) ?: break
                    try { outputStream?.close() } catch (_: Exception) {}
                    outputStream = StreamUtil.openFileOutput(target.path, false)
                    val bytes = ByteArray(8192)
                    while (true) {
                        val count = zipInputStream.read(bytes, 0, 8192)
                        if (count == -1) {
                            break
                        }
                        (outputStream ?: throw java.io.IOException("cannot write " + fileHeader.fileName)).write(bytes, 0, count)
                    }
                    found = true
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogBackupLoad.unzipLegacy", e)
            }
        }
    }
    if (outputStream != null) {
        try {
            outputStream.close()
        } catch (_: Exception) {
        }
    }
    return found
}

fun DialogBackupLoad.openDbItem(context: Context?, db: String?): DbItem? {
    val writableDatabase: SQLiteDatabase?
    val table: String?
    if (context != null && !db.isNullOrEmpty()) {
        var cleared = false
        if ("DbAdsCmd.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbAdsCmd.get(context).writableDatabase
            table = "DbAdsCmd_table"
        } else if ("DbBookAds.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookAds.get(context).writableDatabase
            table = "DbBookAds_table"
        } else if ("DbBookAgent.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookAgent.get(context).writableDatabase
            table = "DbBookAgent_table"
        } else if ("DbBookBlock.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookBlock.get(context).writableDatabase
            table = "DbBookBlock_table"
        } else if ("DbBookFilter.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookFilter.get(context).writableDatabase
            table = "DbBookFilter_table"
        } else if ("DbBookJava.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookJava.get(context).writableDatabase
            table = "DbBookJava_table"
        } else if ("DbBookLink.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookLink.get(context).writableDatabase
            table = "DbBookLink_table"
        } else if ("DbBookLocale.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookLocale.get(context).writableDatabase
            table = "DbBookLocale_table"
        } else if ("DbBookMemo.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookMemo.get(context).writableDatabase
            table = "DbBookMemo_table"
        } else if ("DbBookOver.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookOver.get(context).writableDatabase
            table = "DbBookOver_table"
        } else if ("DbBookPop.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookPop.get(context).writableDatabase
            table = "DbBookPop_table"
        } else if ("DbBookRecent.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookRecent.get(context).writableDatabase
            table = "DbBookRecent_table"
        } else if ("DbBookScript.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookScript.get(context).writableDatabase
            table = "DbBookScript_table"
        } else if ("DbBookSearch.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookSearch.get(context).writableDatabase
            table = "DbBookSearch_table"
        } else if ("DbBookTmem.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookTmem.get(context).writableDatabase
            table = "DbBookTmem_table"
        } else if ("DbBookTrans.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookTrans.get(context).writableDatabase
            table = "DbBookTrans_table"
        } else if ("DbBookUser.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbBookUser.get(context).writableDatabase
            table = "DbBookUser_table"
        } else if ("DbRecentLang.db" == db) {
            val checkSetting = this.checkSetting
            if (!checkSetting.checked) {
                return null
            }
            writableDatabase = DbRecentLang.get(context).writableDatabase
            table = "DbRecentLang_table"
        } else if ("DbBookQuick.db" == db) {
            val checkQuick = this.checkQuick
            if (!checkQuick.checked) {
                return null
            }
            writableDatabase = DbBookQuick.get(context).writableDatabase
            table = "DbBookQuick_table"
        } else if ("DbBookWeb.db" == db) {
            val checkBookmark = this.checkBookmark
            if (!checkBookmark.checked) {
                return null
            }
            writableDatabase = DbBookWeb.get(context).writableDatabase
            table = "DbBookWeb_table"
        } else if ("DbBookHistory.db" == db) {
            val checkHistory = this.checkHistory
            if (!checkHistory.checked) {
                return null
            }
            writableDatabase = DbBookHistory.get(context).writableDatabase
            table = "DbBookHistory_table"
        } else if ("DbBookIcon.db" == db) {
            val checkHistory = this.checkHistory
            if (checkHistory.checked != true && this.checkTabs.checked != true) {
                return null
            }
            writableDatabase = DbBookIcon.get(context).writableDatabase
            table = "DbBookIcon_table"
        } else if ("DbBookTab2.db" == db) {
            val checkTabs = this.checkTabs
            if (!checkTabs.checked) {
                return null
            }
            writableDatabase = DbBookTabOld.get(context).writableDatabase
            table = "DbBookTab2_table"
            cleared = true
        } else if ("DbBookTab3.db" == db) {
            val checkTabs = this.checkTabs
            if (!checkTabs.checked) {
                return null
            }
            writableDatabase = DbBookTab.get(context).writableDatabase
            table = "DbBookTab3_table"
        } else if ("DbTabState.db" == db) {
            val checkTabs = this.checkTabs
            if (!checkTabs.checked) {
                return null
            }
            writableDatabase = DbTabState.get(context).writableDatabase
            table = "DbTabState_table"
        } else if ("DbTabThumb.db" == db) {
            val checkTabs = this.checkTabs
            if (!checkTabs.checked) {
                return null
            }
            writableDatabase = DbTabThumb.get(context).writableDatabase
            table = "DbTabThumb_table"
        } else if ("DbBookPass.db" == db) {
            val checkPassword = this.checkPassword
            if (!checkPassword.checked) {
                return null
            }
            writableDatabase = DbBookPass.get(context).writableDatabase
            table = "DbBookPass_table"
        } else {
            writableDatabase = null
            table = null
        }
        if (writableDatabase != null && table != null) {
            val dbItem = DbItem()
            dbItem.db = writableDatabase
            dbItem.table = table
            dbItem.cleared = cleared
            return dbItem
        }
    }
    return null
}

fun DialogBackupLoad.importLines(context: Context?, section: String?, lines: ArrayList<String?>?) {
    if (context == null || section.isNullOrEmpty() || lines.isNullOrEmpty()) {
        return
    }
    val dbItem = openDbItem(context, section + ".db") ?: return
    val size = lines.size
    var found = false
    var first = true
    for (line in lines) {
        if (isCancelled()) {
            return
        }
        val parts: Array<String?>? = if (line != null) line.split("##").dropLastWhile { it.isEmpty() }
                .toTypedArray() else null
        if (line != null && parts != null && parts.isNotEmpty() && parts.size % 3 == 0) {
            try {
                val length = parts.size
                var contentValues: ContentValues? = null
                var index = 0
                while (index < length) {
                    if (isCancelled()) {
                        return
                    }
                    contentValues = fillValues(
                        contentValues,
                        context,
                        parts[index],
                        parts[index + 1],
                        parts[index + 2]
                    )
                    index += 3
                }
                if (contentValues != null) {
                    if (first) {
                        try {
                            deleteWhere(dbItem.db, dbItem.table, null, null)
                            first = false
                        } catch (_: Exception) {
                            first = false
                        }
                    }
                    insert(dbItem.db, dbItem.table, contentValues)
                    dataChanged = true
                    found = true
                }
            } catch (_: Exception) {
                continue
            }
        }
    }
    if (dbItem.cleared && found) {
        DbBookTab.clearAll(context)
        DbBookTabOld.readTabs(context, false)
        DbBookTabOld.readTabs(context, true)
        deleteWhere(DbBookTabOld.get(context).writableDatabase, "DbBookTab2_table", null, null)
    }
}

/**
 * Whether database [db] of a backup is restored: by the box it was saved under (DialogBackupSave): the settings
 * databases with Settings, the site icons with History or Tabs, the others each with their own box. Saved
 * addresses come opened and are sealed at the next start (DbBookAddr).
 */
fun DialogBackupLoad.wanted(db: String?): Boolean = when (db) {
    "DbBookQuick.db" -> checkQuick.checked == true
    "DbBookWeb.db" -> checkBookmark.checked == true
    "DbBookHistory.db" -> checkHistory.checked == true
    "DbBookTab3.db", "DbTabState.db", "DbTabThumb.db" -> checkTabs.checked == true
    "DbBookIcon.db" -> checkHistory.checked == true || checkTabs.checked == true
    "DbBookPass.db" -> checkPassword.checked == true
    ch.opumlabs.opumbrowser.db.book.DbBookAddr.NAME -> checkAddress.checked == true
    ch.opumlabs.opumbrowser.readlater.DbReadLater.NAME -> checkReadLater.checked == true
    ch.opumlabs.opumbrowser.watch.DbPageWatch.NAME -> checkPageWatch.checked == true
    ch.opumlabs.opumbrowser.highlight.DbHighlight.NAME -> checkHighlight.checked == true
    ch.opumlabs.opumbrowser.ssh.DbSsh.NAME -> checkSsh.checked == true
    else -> checkSetting.checked == true
}

fun DialogBackupLoad.copyBackupFiles(context: Context?, fileArr: Array<File>, secret: Boolean) {
    var nameText: String?
    if (fileArr.isNotEmpty()) {
        if (context == null) {
            return
        }
        val filesDir = context.filesDir.toString() + "/" + (if (secret) ".back" else ".pref")
        val file = File(filesDir)
        if (!file.isDirectory()) {
            file.mkdir()
        }
        val checkSetting = this.checkSetting
        val withImages = checkSetting.checked == true && checkTabs.checked == false
        // the settings files and background pictures only with "Settings" (2026-11-25: they were always restored);
        // the workspace list always, merged with the phone's (see PrefSpace below)
        val withSettings = checkSetting.checked
        val spacesBefore = ch.opumlabs.opumbrowser.pref.store.Workspaces.all()
        val currentBefore = ch.opumlabs.opumbrowser.pref.store.Workspaces.currentNumber()
        val tabsBefore = ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings.tabs.value
        val nextBefore = ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings.next.value
        val dropBefore = ch.opumlabs.opumbrowser.pref.store.WorkspaceSettings.drop.value
        val names: Array<String> =
            if (secret) DialogBackupSave.secretTablesAll else DialogBackupSave.secretTables
        val prefNames: ArrayList<PrefName?> = ArrayList<PrefName?>()
        for (db in names) {
            val prefName = PrefName()
            prefName.db = db
            prefName.fileName = Md5FileNameGenerator().generate(db)
            prefNames.add(prefName)
        }
        for (child in fileArr) {
            val name = child.name
            if (!name.isNullOrEmpty()) {
                val size = prefNames.size
                var index = 0
                while (true) {
                    if (index >= size) {
                        nameText = null
                        break
                    }
                    val prefName: PrefName = prefNames[index] as PrefName
                    index++
                    if (name == prefName.fileName) {
                        nameText = prefName.db
                        break
                    }
                }
                if (!nameText.isNullOrEmpty() && (withSettings || (!secret && "PrefSpace" == nameText))) {
                    val targetPath = "$filesDir/$nameText"
                    val target = File(targetPath)
                    if (target.exists()) {
                        target.delete()
                    }
                    FileNames.copyFile(child.path, targetPath)
                    if (secret) {
                        if ("back.jpg" == nameText || "nor_land.jpg" == nameText) {
                            this.backImageSet = true
                        } else if ("sec_port.jpg" == nameText || "sec_land.jpg" == nameText) {
                            this.secretImageSet = true
                        }
                        stepProgress()
                    } else {
                        if ("PrefSync" == nameText) {
                            if (withImages) {
                                PrefSync.load(context, true)
                                val prefSync = PrefSync.get(context, false)
                                prefSync.putInt(0, "mNormalIndex")
                                prefSync.putInt(0, "mSecretIndex")
                                prefSync.save()
                            
                            }
                        } else if (ch.opumlabs.opumbrowser.pref.PrefBookSync.NAME == nameText) {
                            ch.opumlabs.opumbrowser.pref.PrefBookSync.get(context, true)
                            ch.opumlabs.opumbrowser.sync.BookmarkSyncStore.sealPlain(context)
                            ch.opumlabs.opumbrowser.sync.BookmarkSync.schedule(context)
                        } else if ("PrefSpace" == nameText) {
                            // the backup's workspaces join the phone's: none of the phone's disappears (its rows may
                            // not be in this restore), and those only in the backup come back with their rows
                            ch.opumlabs.opumbrowser.pref.PrefSpace.load(context, true)
                            ch.opumlabs.opumbrowser.pref.store.Workspaces.mergeRestored(context, spacesBefore, currentBefore, tabsBefore, nextBefore, dropBefore)
                        } else if ("PrefImage" == nameText) {
                            PrefImage.load(context, true)
                            val prefImage = PrefImage.get(context, false)
                            prefImage.putInt(ch.opumlabs.opumbrowser.pref.store.ImageSettings.pageIndex.value, "mIndex")
                            prefImage.putInt(0, "mPage")
                            prefImage.save()
                        
                        } else if ("PrefMain" == nameText) {
                            PrefMain.load(context, true)
                            val prefs = PrefMain.get(context, false)
                            prefs.putInt(0, "mStatusHeight")
                            prefs.putBool("mStatusConfirm", false)
                            prefs.putInt(0, "mNaviHeight2")
                            prefs.putBool("mNaviConfirm", false)
                            prefs.save()
                        
                        } else if ("PrefPdf" == nameText) {
                            PrefPdf.load(context, true)
                            val prefPdf = PrefPdf.get(context, false)
                            prefPdf.putInt(0, "mMaxTexSize")
                            prefPdf.putBool("mPayConfirm", false)
                            prefPdf.save()
                        
                        } else if ("PrefRead" == nameText) {
                            PrefRead.load(context, true)
                            val prefRead = PrefRead.get(context, false)
                            prefRead.putBool("mUserFont", false)
                            prefRead.putString("mFontPath", "")
                            prefRead.save()
                        
                        } else if ("PrefSecret" == nameText) {
                            PrefSecret.load(context, true)
                            val prefSecret = PrefSecret.get(context, false)
                            prefSecret.putBool("mLockSkip", false)
                            // a fingerprint lock this phone cannot open (no fingerprint, face or screen lock set
                            // up) would only open by resetting it, which deletes data: it is turned off instead
                            // and the restart note says so (2026-11-28)
                            if (!ch.opumlabs.opumbrowser.lock.FingerActivity.canUnlock(context)) {
                                for (key in ch.opumlabs.opumbrowser.lock.FingerActivity.LOCK_TYPE_KEYS) {
                                    if (prefSecret.readInt(0, key) == 4) {
                                        prefSecret.putInt(0, key)
                                        lockTurnedOff = true
                                    }
                                }
                            }
                            prefSecret.save()
                        
                        } else if ("PrefTts" == nameText) {
                            PrefTts.load(context, true)
                            val prefTts = PrefTts.get(context, false)
                            prefTts.putBool("mSkipKeypad", false)
                            if (TtsSettings.vpnMode.value) {
                                try {
                                    if (VpnService.prepare(context) != null) {
                                        TtsSettings.editLocal { set(TtsSettings.vpnMode, false) }
                                        prefTts.putBool("mVpnMode", false)
                                    }
                                } catch (e: Exception) {
                                    AppLog.skipped("DialogBackupLoad.copyBackupFiles", e)
                                }
                            }
                            prefTts.save()
                        
                        } else if ("PrefWeb" == nameText) {
                            val backImageSet = this.backImageSet
                            val secretImageSet = this.secretImageSet
                            PrefWeb.load(context, true)
                            val prefWeb: PrefWeb? = if ((!BrowserSettings.quickBack.value || !backImageSet || !BrowserSettings.quickBackSecret.value || !secretImageSet)) PrefWeb.get(
                                    context,
                                    false
                                ) else null
                            if ((!BrowserSettings.quickBack.value || !backImageSet || !BrowserSettings.quickBackSecret.value || !secretImageSet) && prefWeb != null) {
                                if (BrowserSettings.quickBack.value && !backImageSet) {
                                    prefWeb.putBool("mQuickBack", false)
                                }
                                if (BrowserSettings.quickBackSecret.value && !secretImageSet) {
                                    prefWeb.putBool("mQckBckSec", false)
                                }
                                prefWeb.save()
                            }
                        } else if ("PrefZone" == nameText) {
                            PrefZone.load(context, context.resources, true)
                            val prefZone = PrefZone.get(context, false)
                            prefZone.putBool("mUserFont", false)
                            prefZone.putString("mFontPath", "")
                            prefZone.save()
                        
                        } else if ("PrefZtwo" == nameText) {
                            PrefZtwo.load(context, true)
                            val prefZtwo = PrefZtwo.get(context, false)
                            prefZtwo.putString("mAppAgent", "")
                            prefZtwo.save()
                        
                        }
                        dataChanged = true
                        stepProgress()
                    }
                }
            }
        }
    }
}
