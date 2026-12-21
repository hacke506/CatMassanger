package com.example.massanger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoAccountsTest {
    @Test
    fun registrationAndLogin() {
        assertTrue(DemoAccounts.register("ivan@example.com", "first"))
        assertFalse(DemoAccounts.register("Ivan@example.com", "other"))
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login("ivan", "first"))
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login("IVAN@example.com", "first"))
        assertEquals(DemoAccounts.Result.INVALID, DemoAccounts.login("ivan", "other"))
        assertEquals(DemoAccounts.Result.INVALID, DemoAccounts.login("unknown", "first"))
    }

    @Test
    fun editProfileAndSignInAgain() {
        val old = "old@example.org"
        val new = "new@example.org"
        val other = "other@example.org"
        assertTrue(DemoAccounts.register(old, "secret"))
        assertTrue(DemoAccounts.register(other, "secret"))
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login(old, "secret"))
        val original = checkNotNull(DemoAccounts.current)
        assertFalse(DemoAccounts.update(original, original.copy(email = other)))
        val updated = UserProfile(new, "Name", "+123456789", byteArrayOf(1, 2))
        assertTrue(DemoAccounts.update(original, updated))
        DemoAccounts.logout()
        assertEquals(null, DemoAccounts.current)
        assertEquals(DemoAccounts.Result.INVALID, DemoAccounts.login(old, "secret"))
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login(new, "secret"))
        assertEquals(updated, DemoAccounts.current)
        DemoAccounts.logout()
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login(other, "secret"))
        assertEquals(null, DemoAccounts.current?.avatar)
        DemoAccounts.logout()
    }

    @Test
    fun sameLoginRequiresFullEmail() {
        DemoAccounts.register("anna@example.com", "one")
        DemoAccounts.register("anna@example.org", "two")
        assertEquals(DemoAccounts.Result.NEED_EMAIL, DemoAccounts.login("anna", "one"))
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login("anna@example.org", "two"))
    }
}
