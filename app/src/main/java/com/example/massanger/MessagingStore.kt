package com.example.massanger

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.core.database.sqlite.transaction

internal fun createMessagingTables(db: SQLiteDatabase) {
    for (table in listOf("contacts", "contact_blocks")) {
        db.execSQL("""
            CREATE TABLE $table (
                owner TEXT NOT NULL REFERENCES users(id),
                person TEXT NOT NULL REFERENCES users(id),
                PRIMARY KEY(owner, person), CHECK(owner <> person)
            )
        """.trimIndent())
    }
    db.execSQL("""
        CREATE TABLE messages (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sender TEXT NOT NULL REFERENCES users(id),
            receiver TEXT NOT NULL REFERENCES users(id),
            body TEXT NOT NULL,
            sent_at INTEGER NOT NULL,
            edited INTEGER NOT NULL DEFAULT 0,
            is_read INTEGER NOT NULL DEFAULT 0,
            CHECK(sender <> receiver)
        )
    """.trimIndent())
    db.execSQL("CREATE INDEX messages_sender ON messages(sender, receiver, id)")
    db.execSQL("CREATE INDEX messages_receiver ON messages(receiver, sender, id)")
}

internal data class Person(val id: String, val name: String, val login: String)
internal data class ChatRow(val person: Person, val latest: String?, val unread: Int)
internal data class ChatMessage(val id: Long, val mine: Boolean, val body: String, val sentAt: Long, val edited: Boolean)

internal class MessagingStore(private val db: SQLiteDatabase, private val me: String) {
    fun people(query: String, savedOnly: Boolean): List<Person> {
        val term = query.normalizedLoginQuery()
        if (term.isEmpty() && query.isNotBlank()) return emptyList()
        val join = if (savedOnly) "JOIN contacts c ON c.person = u.id AND c.owner = ?" else ""
        val args = if (savedOnly) arrayOf(me, me) else arrayOf(me)
        return db.rawQuery(
            "SELECT u.id, u.nickname, u.email FROM users u $join WHERE u.id <> ? ORDER BY u.nickname, u.id", args
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val email = cursor.getString(2)
                    val person = Person(cursor.getString(0), cursor.getString(1), email.loginFromEmail())
                    val matches = if ('@' in term) email.equals(term, ignoreCase = true)
                    else person.name.contains(term, ignoreCase = true) ||
                        person.login.contains(term, ignoreCase = true)
                    if (matches) add(person)
                }
            }
        }
    }

    fun person(id: String): Person? = db.rawQuery(
        "SELECT id, nickname, email FROM users WHERE id = ? AND id <> ?", arrayOf(id, me)
    ).use { if (it.moveToFirst()) Person(it.getString(0), it.getString(1), it.getString(2).loginFromEmail()) else null }

    fun saved(id: String) = hasLink("contacts", id)
    fun blocked(id: String) = hasLink("contact_blocks", id)

    private fun hasLink(table: String, id: String) = db.rawQuery(
        "SELECT 1 FROM $table WHERE owner = ? AND person = ?", arrayOf(me, id)
    ).use { it.moveToFirst() }

    fun setSaved(id: String, enabled: Boolean) = setLink("contacts", id, enabled)
    fun setBlocked(id: String, enabled: Boolean) = setLink("contact_blocks", id, enabled)

    private fun setLink(table: String, id: String, enabled: Boolean) {
        if (enabled) {
            requireNotNull(person(id))
            if (!hasLink(table, id)) {
                db.insertOrThrow(table, null, ContentValues().apply {
                    put("owner", me)
                    put("person", id)
                })
            }
        } else db.delete(table, "owner = ? AND person = ?", arrayOf(me, id))
    }

    fun chatSearch(query: String): List<ChatRow> {
        val term = query.trim()
        val chats = chats("")
        if (term.isEmpty() && chats.isNotEmpty()) return chats

        val matchingPeople = people(term, savedOnly = false).associateBy { it.id }
        val matches = chats.filter {
            it.person.id in matchingPeople || it.latest?.contains(term, ignoreCase = true) == true
        }
        val existing = matches.mapTo(mutableSetOf()) { it.person.id }
        return matches + matchingPeople.values.filterNot { it.id in existing }.map { ChatRow(it, null, 0) }
    }

    fun chats(query: String): List<ChatRow> = db.rawQuery("""
        SELECT u.id, u.nickname, m.body, thread.unread, u.email
        FROM (
            SELECT CASE WHEN sender = ? THEN receiver ELSE sender END AS peer,
                MAX(id) AS latest_id,
                SUM(CASE WHEN receiver = ? AND is_read = 0 THEN 1 ELSE 0 END) AS unread
            FROM messages WHERE sender = ? OR receiver = ? GROUP BY peer
        ) thread JOIN users u ON u.id = thread.peer JOIN messages m ON m.id = thread.latest_id
        ORDER BY thread.latest_id DESC
    """.trimIndent(), arrayOf(me, me, me, me)).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val name = cursor.getString(1)
                val latest = cursor.getString(2)
                if (name.contains(query, true) || latest.contains(query, true)) {
                    add(ChatRow(Person(cursor.getString(0), name, cursor.getString(4).loginFromEmail()), latest, cursor.getInt(3)))
                }
            }
        }
    }

    fun messages(peer: String, before: Long?): List<ChatMessage> = db.transaction {
        if (before == null) {
            update("messages", ContentValues().apply { put("is_read", 1) },
                "receiver = ? AND sender = ? AND is_read = 0", arrayOf(me, peer))
        }
        val cutoff = if (before == null) "" else "AND id < ?"
        val args = arrayOf(me, peer, peer, me) +
            (before?.let { arrayOf(it.toString()) } ?: emptyArray())
        rawQuery("""
            SELECT id, sender, body, sent_at, edited FROM messages
            WHERE ((sender = ? AND receiver = ?) OR (sender = ? AND receiver = ?)) $cutoff
            ORDER BY id DESC LIMIT 100
        """.trimIndent(), args).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(ChatMessage(
                    cursor.getLong(0), cursor.getString(1) == me, cursor.getString(2),
                    cursor.getLong(3), cursor.getInt(4) != 0
                ))
            }.asReversed()
        }
    }

    private fun canSend(peer: String) = db.rawQuery("""
        SELECT 1 FROM users
        WHERE id = ? AND id <> ? AND blocked_until <= ?
        AND NOT EXISTS (SELECT 1 FROM contact_blocks
            WHERE (owner = ? AND person = ?) OR (owner = ? AND person = ?))
    """.trimIndent(), arrayOf(peer, me, System.currentTimeMillis().toString(), me, peer, peer, me)).use {
        it.moveToFirst()
    }

    fun send(peer: String, body: String): Boolean = db.transaction {
        if (body.isBlank() || body.length > 2000 || !canSend(peer)) return@transaction false
        insertOrThrow("messages", null, ContentValues().apply {
            put("sender", me)
            put("receiver", peer)
            put("body", body)
            put("sent_at", System.currentTimeMillis())
        })
        true
    }

    fun edit(peer: String, id: Long, body: String): Boolean {
        if (body.isBlank() || body.length > 2000 || !canSend(peer)) return false
        return db.update("messages", ContentValues().apply {
            put("body", body)
            put("edited", 1)
        }, "id = ? AND sender = ? AND receiver = ?", arrayOf(id.toString(), me, peer)) == 1
    }

    fun delete(peer: String, id: Long) {
        db.delete("messages", "id = ? AND sender = ? AND receiver = ?", arrayOf(id.toString(), me, peer))
    }
}
