package ch.opumlabs.opumbrowser.ssh

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.book.PassCrypt
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/** A saved server. [auth]: [AUTH_ASK] the password each time, [AUTH_PASSWORD] the saved one, [AUTH_KEY] key [keyId]. */
data class SshHost(
    val id: Long = 0,
    val name: String,
    val host: String,
    val port: Int = 22,
    val user: String,
    val auth: Int = AUTH_ASK,
    val keyId: Long = 0,
    /** The saved password, sealed (see [PassCrypt]); null when none is saved. */
    val sealedPass: String? = null,
    val color: Int = 0,
    val sort: Int = 0,
    val last: Long = 0,
    /** The saved login ([SshLogin]) it signs in with when [auth] is [AUTH_LOGIN]. */
    val loginId: Long = 0,
) {
    val target: SshTarget get() = SshTarget(user, host, port)
    val title: String get() = name.ifBlank { target.label() }

    companion object {
        const val AUTH_ASK = 0
        const val AUTH_PASSWORD = 1
        const val AUTH_KEY = 2
        /** With the saved login [loginId]: its user name, its password and / or its key. */
        const val AUTH_LOGIN = 3
    }
}

/**
 * A saved login (2026-12-06): a user name with a password (sealed) and / or one of the user's keys ([keyId], 0 = none).
 * Several servers can share one; changing it changes them all.
 */
data class SshLogin(
    val id: Long = 0,
    val name: String,
    val user: String,
    val sealedPass: String? = null,
    val keyId: Long = 0,
) {
    val title: String get() = name.ifBlank { user }
}

/** A key of the user's: [publicText] as in `authorized_keys`; the private key (OpenSSH text) and passphrase sealed. */
data class SshKey(
    val id: Long = 0,
    val name: String,
    val type: String,
    val publicText: String,
    val sealedPrivate: String?,
    val sealedPhrase: String? = null,
    val added: Long = System.currentTimeMillis(),
)

/**
 * The SSH client's data (2026-12-06): saved servers, the user's keys and the server keys already trusted (the app's
 * known_hosts). Private keys and saved passwords are sealed with the Android keystore like saved passwords
 * ([PassCrypt]); a backup writes them opened inside the password-protected backup ([openAllIn]) and a restore seals
 * them again ([sealPlain]). In backups as its own part ([NAME]).
 */
class DbSsh private constructor(context: Context?) : SQLiteOpenHelper(context, NAME, null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $HOSTS (_id INTEGER PRIMARY KEY, _name TEXT, _host TEXT, _port INTEGER, _user TEXT, _auth INTEGER, " +
                "_key INTEGER, _pass TEXT, _color INTEGER, _sort INTEGER, _last INTEGER, _login INTEGER DEFAULT 0);"
        )
        createLogins(db)
        db.execSQL(
            "CREATE TABLE $KEYS (_id INTEGER PRIMARY KEY, _name TEXT, _type TEXT, _public TEXT, _private TEXT, _phrase TEXT, _added INTEGER);"
        )
        db.execSQL("CREATE TABLE $KNOWN (_hostport TEXT PRIMARY KEY, _type TEXT, _key TEXT, _added INTEGER);")
    }

    /** Version 2 (2026-12-06): saved logins. An older file (also one a restore brought in) gets the table here. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $HOSTS ADD COLUMN _login INTEGER DEFAULT 0;")
            createLogins(db)
        }
    }

    private fun createLogins(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS $LOGINS (_id INTEGER PRIMARY KEY, _name TEXT, _user TEXT, _pass TEXT, _key INTEGER DEFAULT 0);")
    }

    companion object {
        const val NAME = "DbSsh.db"
        const val HOSTS = "hosts"
        const val KEYS = "keys"
        const val KNOWN = "known"
        const val LOGINS = "logins"

        /** Bumped on every change, so open lists reload. */
        val version = MutableStateFlow(0)

        @Volatile
        private var cached: DbSsh? = null

        fun get(context: Context?): DbSsh {
            cached?.let { return it }
            synchronized(DbSsh::class.java) {
                cached?.let { return it }
                return DbSsh(FileNames.appContextOf(context)).also { cached = it }
            }
        }

        /** After a restore replaced the file: the next [get] opens it again. */
        fun forget() {
            synchronized(DbSsh::class.java) {
                try { cached?.close() } catch (e: Exception) { AppLog.skipped("DbSsh.forget", e) }
                cached = null
            }
            version.value++
        }

        private fun db(context: Context?): SQLiteDatabase = get(context).writableDatabase
        private fun changed() { version.value++ }

        // ---- hosts

        fun hosts(context: Context?): List<SshHost> =
            db(context).query(HOSTS, null, null, null, null, null, "_sort, _name COLLATE NOCASE").use { c ->
                buildList { while (c.moveToNext()) add(hostOf(c)) }
            }

        fun host(context: Context?, id: Long): SshHost? =
            db(context).query(HOSTS, null, "_id=?", arrayOf(id.toString()), null, null, null).use { c -> if (c.moveToFirst()) hostOf(c) else null }

        /** Saves [host] (new when its id is 0) and returns its id. */
        fun saveHost(context: Context?, host: SshHost): Long {
            val v = ContentValues().apply {
                put("_name", host.name); put("_host", host.host); put("_port", host.port); put("_user", host.user)
                put("_auth", host.auth); put("_key", host.keyId); put("_pass", host.sealedPass); put("_color", host.color)
                put("_sort", host.sort); put("_last", host.last); put("_login", host.loginId)
            }
            val db = db(context)
            val id = if (host.id == 0L) db.insert(HOSTS, null, v) else host.id.also { db.update(HOSTS, v, "_id=?", arrayOf(it.toString())) }
            changed()
            return id
        }

        fun touchHost(context: Context?, id: Long) {
            db(context).update(HOSTS, ContentValues().apply { put("_last", System.currentTimeMillis()) }, "_id=?", arrayOf(id.toString()))
        }

        /** Deletes the server, and its trusted key once no other saved server has the same address and port
         *  (so it is asked about again next time, as for a new server). */
        fun deleteHost(context: Context?, id: Long) {
            val gone = host(context, id)
            db(context).delete(HOSTS, "_id=?", arrayOf(id.toString()))
            if (gone != null && hosts(context).none { it.host == gone.host && it.port == gone.port }) {
                forgetKnown(context, "${gone.host}:${gone.port}")
            }
            changed()
        }

        private fun hostOf(c: Cursor) = SshHost(
            id = c.getLong(c.getColumnIndexOrThrow("_id")),
            name = c.getString(c.getColumnIndexOrThrow("_name")) ?: "",
            host = c.getString(c.getColumnIndexOrThrow("_host")) ?: "",
            port = c.getInt(c.getColumnIndexOrThrow("_port")),
            user = c.getString(c.getColumnIndexOrThrow("_user")) ?: "",
            auth = c.getInt(c.getColumnIndexOrThrow("_auth")),
            keyId = c.getLong(c.getColumnIndexOrThrow("_key")),
            sealedPass = c.getString(c.getColumnIndexOrThrow("_pass")),
            color = c.getInt(c.getColumnIndexOrThrow("_color")),
            sort = c.getInt(c.getColumnIndexOrThrow("_sort")),
            last = c.getLong(c.getColumnIndexOrThrow("_last")),
            loginId = c.getLong(c.getColumnIndexOrThrow("_login")),
        )

        // ---- keys

        fun keys(context: Context?): List<SshKey> =
            db(context).query(KEYS, null, null, null, null, null, "_name COLLATE NOCASE").use { c ->
                buildList { while (c.moveToNext()) add(keyOf(c)) }
            }

        fun key(context: Context?, id: Long): SshKey? =
            db(context).query(KEYS, null, "_id=?", arrayOf(id.toString()), null, null, null).use { c -> if (c.moveToFirst()) keyOf(c) else null }

        fun saveKey(context: Context?, key: SshKey): Long {
            val v = ContentValues().apply {
                put("_name", key.name); put("_type", key.type); put("_public", key.publicText)
                put("_private", key.sealedPrivate); put("_phrase", key.sealedPhrase); put("_added", key.added)
            }
            val db = db(context)
            val id = if (key.id == 0L) db.insert(KEYS, null, v) else key.id.also { db.update(KEYS, v, "_id=?", arrayOf(it.toString())) }
            changed()
            return id
        }

        fun renameKey(context: Context?, id: Long, name: String) {
            db(context).update(KEYS, ContentValues().apply { put("_name", name) }, "_id=?", arrayOf(id.toString()))
            changed()
        }

        /** Deletes the key; servers that used it ask for the password from then on. */
        fun deleteKey(context: Context?, id: Long) {
            val db = db(context)
            db.delete(KEYS, "_id=?", arrayOf(id.toString()))
            db.update(HOSTS, ContentValues().apply { put("_auth", SshHost.AUTH_ASK); put("_key", 0) }, "_key=? AND _auth=?", arrayOf(id.toString(), SshHost.AUTH_KEY.toString()))
            db.update(LOGINS, ContentValues().apply { put("_key", 0) }, "_key=?", arrayOf(id.toString()))
            changed()
        }

        private fun keyOf(c: Cursor) = SshKey(
            id = c.getLong(c.getColumnIndexOrThrow("_id")),
            name = c.getString(c.getColumnIndexOrThrow("_name")) ?: "",
            type = c.getString(c.getColumnIndexOrThrow("_type")) ?: "",
            publicText = c.getString(c.getColumnIndexOrThrow("_public")) ?: "",
            sealedPrivate = c.getString(c.getColumnIndexOrThrow("_private")),
            sealedPhrase = c.getString(c.getColumnIndexOrThrow("_phrase")),
            added = c.getLong(c.getColumnIndexOrThrow("_added")),
        )

        // ---- saved logins

        fun logins(context: Context?): List<SshLogin> =
            db(context).query(LOGINS, null, null, null, null, null, "_name COLLATE NOCASE, _user COLLATE NOCASE").use { c ->
                buildList { while (c.moveToNext()) add(loginOf(c)) }
            }

        fun login(context: Context?, id: Long): SshLogin? =
            db(context).query(LOGINS, null, "_id=?", arrayOf(id.toString()), null, null, null).use { c -> if (c.moveToFirst()) loginOf(c) else null }

        /** Saves [login] (new when its id is 0) and returns its id. */
        fun saveLogin(context: Context?, login: SshLogin): Long {
            val v = ContentValues().apply {
                put("_name", login.name); put("_user", login.user); put("_pass", login.sealedPass); put("_key", login.keyId)
            }
            val db = db(context)
            val id = if (login.id == 0L) db.insert(LOGINS, null, v) else login.id.also { db.update(LOGINS, v, "_id=?", arrayOf(it.toString())) }
            // the servers that use it show and use its user name
            db.update(HOSTS, ContentValues().apply { put("_user", login.user) }, "_login=? AND _auth=?", arrayOf(id.toString(), SshHost.AUTH_LOGIN.toString()))
            changed()
            return id
        }

        /** How many saved servers sign in with login [id]. */
        fun loginUsers(context: Context?, id: Long): Int =
            hosts(context).count { it.auth == SshHost.AUTH_LOGIN && it.loginId == id }

        /** Deletes the login; servers that used it ask for the password from then on (their user name stays). */
        fun deleteLogin(context: Context?, id: Long) {
            val db = db(context)
            val user = login(context, id)?.user ?: ""
            db.delete(LOGINS, "_id=?", arrayOf(id.toString()))
            db.update(
                HOSTS, ContentValues().apply { put("_auth", SshHost.AUTH_ASK); put("_login", 0); put("_user", user) },
                "_login=? AND _auth=?", arrayOf(id.toString(), SshHost.AUTH_LOGIN.toString()),
            )
            changed()
        }

        private fun loginOf(c: Cursor) = SshLogin(
            id = c.getLong(c.getColumnIndexOrThrow("_id")),
            name = c.getString(c.getColumnIndexOrThrow("_name")) ?: "",
            user = c.getString(c.getColumnIndexOrThrow("_user")) ?: "",
            sealedPass = c.getString(c.getColumnIndexOrThrow("_pass")),
            keyId = c.getLong(c.getColumnIndexOrThrow("_key")),
        )

        // ---- known server keys ([hostPort] is `host:port`)

        /** The trusted key of [hostPort]: type and Base64 blob; null when none is known yet. */
        fun known(context: Context?, hostPort: String): Pair<String, String>? =
            db(context).query(KNOWN, arrayOf("_type", "_key"), "_hostport=?", arrayOf(hostPort), null, null, null).use { c ->
                if (c.moveToFirst()) (c.getString(0) ?: "") to (c.getString(1) ?: "") else null
            }

        fun setKnown(context: Context?, hostPort: String, type: String, keyBase64: String) {
            val v = ContentValues().apply { put("_hostport", hostPort); put("_type", type); put("_key", keyBase64); put("_added", System.currentTimeMillis()) }
            db(context).insertWithOnConflict(KNOWN, null, v, SQLiteDatabase.CONFLICT_REPLACE)
        }

        fun forgetKnown(context: Context?, hostPort: String) {
            db(context).delete(KNOWN, "_hostport=?", arrayOf(hostPort))
        }

        // ---- backups

        /** Seals what a restore brought in opened (passwords, private keys, passphrases). */
        fun sealPlain(context: Context?) {
            if (context == null) return
            try {
                val db = db(context)
                sealColumns(db, HOSTS, arrayOf("_pass"))
                sealColumns(db, KEYS, arrayOf("_private", "_phrase"))
                sealColumns(db, LOGINS, arrayOf("_pass"))
            } catch (e: Exception) {
                AppLog.skipped("DbSsh.sealPlain", e)
            }
        }

        /** Opens every sealed value in [copy], a copy of the database made for a backup (see [PassCrypt]). */
        fun openAllIn(copy: File) {
            val db = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                openColumns(db, HOSTS, arrayOf("_pass"))
                openColumns(db, KEYS, arrayOf("_private", "_phrase"))
                if (hasTable(db, LOGINS)) openColumns(db, LOGINS, arrayOf("_pass"))
            } finally {
                db.close()
            }
        }

        private fun hasTable(db: SQLiteDatabase, table: String): Boolean =
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use { it.moveToFirst() }

        private fun sealColumns(db: SQLiteDatabase, table: String, columns: Array<String>) = rewrite(db, table, columns) { v ->
            if (v.isEmpty() || PassCrypt.isSealed(v)) null else PassCrypt.seal(v)
        }

        private fun openColumns(db: SQLiteDatabase, table: String, columns: Array<String>) = rewrite(db, table, columns) { v ->
            if (PassCrypt.isSealed(v)) PassCrypt.open(v) else null
        }

        private fun rewrite(db: SQLiteDatabase, table: String, columns: Array<String>, change: (String) -> String?) {
            db.query(table, arrayOf("_id", *columns), null, null, null, null, null).use { c ->
                while (c.moveToNext()) {
                    val v = ContentValues()
                    columns.forEachIndexed { i, col ->
                        val old = c.getString(i + 1) ?: return@forEachIndexed
                        change(old)?.let { v.put(col, it) }
                    }
                    if (v.size() > 0) db.update(table, v, "_id=?", arrayOf(c.getLong(0).toString()))
                }
            }
        }
    }
}
