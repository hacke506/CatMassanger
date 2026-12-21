package com.example.massanger

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MessagingStoreTest {
    @Test
    fun accountsAndSearchSurviveClosingTheDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val path = File.createTempFile("massanger-search-", ".db", context.cacheDir)
        try {
            val first = Account(UserProfile("owner@example.org"), byteArrayOf(1), byteArrayOf(2), "test")
            val second = Account(UserProfile("persisted@example.org", nickname = "Другой ник"),
                byteArrayOf(3), byteArrayOf(4), "test")
            withDatabase(context, path) { database ->
                database.write(database.read() + listOf(first, second))
                val store = MessagingStore(database.writableDatabase, first.id)
                store.setSaved(second.id, true)
                assertTrue(store.send(second.id, "Сохранилось"))
            }
            withDatabase(context, path) { database ->
                assertTrue(database.read().any { it.id == second.id && it.profile.email == second.profile.email })
                val store = MessagingStore(database.writableDatabase, first.id)
                val person = store.people(" @PERSISTED ", savedOnly = false).single()
                assertEquals(second.id, person.id)
                assertEquals("Другой ник", person.name)
                assertEquals("persisted", person.login)
                assertEquals(second.id, store.people("", savedOnly = true).single().id)
                assertEquals("Сохранилось", store.chatSearch("persisted").single().latest)
            }
        } finally {
            SQLiteDatabase.deleteDatabase(path)
        }
    }

    private fun withDatabase(context: android.content.Context, path: File, action: (LocalAccounts) -> Unit) {
        val database = LocalAccounts(context, path)
        try {
            action(database)
        } finally {
            database.close()
        }
    }

    @Test
    fun messagesAndContactsBelongToTheirAccounts() {
        SQLiteDatabase.create(null).use { db ->
            db.setForeignKeyConstraintsEnabled(true)
            db.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY, nickname TEXT, email TEXT NOT NULL, blocked_until INTEGER NOT NULL)")
            db.execSQL("INSERT INTO users VALUES ('first', 'Анна', 'anna@example.com', 0), ('second', 'Борис', 'bobby@example.com', 0), ('other', 'Вера', 'vera@example.com', 0)")
            createMessagingTables(db)
            val first = MessagingStore(db, "first")
            val second = MessagingStore(db, "second")
            val other = MessagingStore(db, "other")
            assertEquals("second", first.people("борис", false).single().id)
            assertEquals("second", first.people(" @BOBBY ", false).single().id)
            assertEquals("second", first.people("bobby@example.com", false).single().id)
            assertTrue(first.people("anna@example.com", false).isEmpty())
            assertEquals(setOf("second", "other"), first.chatSearch("").map { it.person.id }.toSet())
            assertTrue(first.chatSearch("").all { it.latest == null })
            assertTrue(first.people("", savedOnly = true).isEmpty())
            assertEquals("second", first.chatSearch("bobby").single().person.id)
            assertNull(first.chatSearch("bobby").single().latest)
            first.setSaved("second", true)
            assertTrue(first.saved("second"))
            assertFalse(second.saved("first"))
            assertTrue(first.send("second", "Привет"))
            assertEquals("Привет", first.chatSearch("").single().latest)
            assertEquals("Привет", first.chatSearch("bobby").single().latest)
            assertEquals("second", first.chatSearch("привет").single().person.id)
            assertEquals(1, second.chats("").single().unread)
            assertTrue(other.chats("").isEmpty())
            val incoming = second.messages("first", null).single()
            assertFalse(incoming.mine)
            assertEquals(0, second.chats("").single().unread)
            assertFalse(second.edit("first", incoming.id, "Чужой текст"))
            second.delete("first", incoming.id)
            assertTrue(first.edit("second", incoming.id, "Новый текст"))
            assertEquals("Новый текст", second.messages("first", null).single().body)
            second.setBlocked("first", true)
            assertFalse(first.send("second", "Заблокировано"))
            assertFalse(second.send("first", "Заблокировано"))
            second.setBlocked("first", false)
            assertTrue(second.send("first", "Ответ"))
        }
    }
}
