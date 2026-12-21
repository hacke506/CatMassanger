package com.example.massanger

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import android.os.Build
import android.util.AtomicFile
import android.util.Base64
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal class LocalAccounts(
    context: Context,
    database: File = File(context.noBackupFilesDir, "massanger.db")
) : SQLiteOpenHelper(context, database.path, null, 2), AccountStore {
    companion object {
        private var instance: LocalAccounts? = null

        @Synchronized fun shared(context: Context): LocalAccounts =
            instance ?: LocalAccounts(context.applicationContext).also { instance = it }
    }

    private val file = AtomicFile(File(context.noBackupFilesDir, "local_accounts.json"))

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    private fun legacyAccounts(): List<Account> {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return emptyList()
        val data = JSONArray(file.readFully().toString(Charsets.UTF_8))
        return List(data.length()) { index ->
            val item = data.getJSONObject(index)
            fun bytes(key: String) = Base64.decode(item.getString(key), Base64.DEFAULT)
            val profile = UserProfile(item.getString("email"), item.getString("nickname"),
                item.getString("phone"), if (item.has("avatar")) bytes("avatar") else null)
            Account(profile, bytes("salt"), bytes("hash"), item.getString("algorithm"))
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE users (
                id TEXT PRIMARY KEY NOT NULL,
                email TEXT COLLATE NOCASE UNIQUE NOT NULL,
                nickname TEXT NOT NULL,
                phone TEXT NOT NULL,
                avatar BLOB,
                salt BLOB NOT NULL,
                password_hash BLOB NOT NULL,
                algorithm TEXT NOT NULL,
                role TEXT NOT NULL DEFAULT 'USER' CHECK(role IN ('USER','MODERATOR','ADMIN')),
                blocked_until INTEGER NOT NULL DEFAULT 0
            )
        """.trimIndent())
        createMessagingTables(db)
        val legacy = legacyAccounts()
        legacy.forEach { db.insertOrThrow("users", null, it.values()) }
        for (sample in sampleAccounts()) {
            if (legacy.none { it.profile.email.equals(sample.profile.email, ignoreCase = true) }) {
                db.insertOrThrow("users", null, sample.values())
            }
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == 2)
        createMessagingTables(db)
    }

    private fun Account.values() = ContentValues().apply {
        put("id", id)
        put("email", profile.email)
        put("nickname", profile.nickname)
        put("phone", profile.phone)
        put("avatar", profile.avatar)
        put("salt", salt)
        put("password_hash", hash)
        put("algorithm", algorithm)
        put("role", role.name)
        put("blocked_until", blockedUntil)
    }

    private var previous = emptyMap<String, Account>()

    override fun read(): List<Account> {
        val accounts = mutableListOf<Account>()
        readableDatabase.rawQuery(
            "SELECT email,nickname,phone,avatar,salt,password_hash,algorithm,id,role,blocked_until FROM users",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val avatar = if (cursor.isNull(3)) null else cursor.getBlob(3)
                val profile = UserProfile(cursor.getString(0), cursor.getString(1), cursor.getString(2), avatar)
                accounts.add(Account(profile, cursor.getBlob(4), cursor.getBlob(5), cursor.getString(6),
                    cursor.getString(7), Role.valueOf(cursor.getString(8)), cursor.getLong(9)))
            }
        }
        previous = accounts.associateBy { it.id }
        return accounts
    }

    override fun write(accounts: List<Account>) {
        writableDatabase.transaction {
            for (account in accounts) {
                val old = previous[account.id]
                if (old === account) continue
                if (old == null) insertOrThrow("users", null, account.values())
                else check(update("users", account.values(), "id = ?", arrayOf(account.id)) == 1)
            }
        }
        previous = accounts.associateBy { it.id }
    }
}

internal fun <T> AppCompatActivity.accountTask(
    work: () -> T,
    done: (T) -> Unit
) {
    val submit = findViewById<android.view.View>(R.id.submit)
    submit.isEnabled = false
    lifecycleScope.launch {
        val result = try {
            withContext(Dispatchers.IO) {
                val method = if (Build.VERSION.SDK_INT >= 26) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
                DemoAccounts.open(LocalAccounts.shared(applicationContext), method)
                work()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Toast.makeText(this@accountTask, R.string.storage_error, Toast.LENGTH_SHORT).show()
            return@launch
        } finally {
            submit.isEnabled = true
        }
        done(result)
    }
}
