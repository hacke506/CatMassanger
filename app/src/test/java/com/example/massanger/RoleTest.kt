package com.example.massanger

import org.junit.Assert.*
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class RoleTest {
    @Test fun hierarchyAndBlocking() {
        val method = "PBKDF2WithHmacSHA256"
        val salt = ByteArray(16)
        val hash = SecretKeyFactory.getInstance(method)
            .generateSecret(PBEKeySpec("test".toCharArray(), salt, 600_000, 256)).encoded
        val admin = Account(UserProfile("chief@example.org"), salt, hash, method, role = Role.ADMIN)
        val mod = Account(UserProfile("mod@example.org"), salt, hash, method, role = Role.MODERATOR)
        val memory = object : AccountStore {
            var rows = listOf(admin, mod)
            override fun read() = rows
            override fun write(accounts: List<Account>) { rows = accounts }
        }
        DemoAccounts.open(memory, method)
        assertTrue(DemoAccounts.register("member@example.org", "test"))
        val member = memory.rows.last()
        assertEquals(Role.USER, member.role)
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login("mod", "test"))
        assertEquals(listOf(member.id), DemoAccounts.members().map { it.id })
        assertFalse(DemoAccounts.moderate(admin.id, Action.BAN_PERMANENT))
        assertFalse(DemoAccounts.moderate(mod.id, Action.BAN_DAY))
        assertFalse(DemoAccounts.moderate(member.id, Action.MAKE_ADMIN))
        assertTrue(DemoAccounts.moderate(member.id, Action.BAN_PERMANENT))
        DemoAccounts.logout()
        assertEquals(DemoAccounts.Result.BLOCKED, DemoAccounts.login("member", "test"))
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login("chief", "test"))
        assertTrue(DemoAccounts.moderate(member.id, Action.UNBAN))
        assertTrue(DemoAccounts.moderate(member.id, Action.MAKE_MODERATOR))
        assertTrue(DemoAccounts.moderate(mod.id, Action.BAN_DAY))
        assertFalse(DemoAccounts.moderate(admin.id, Action.MAKE_USER))
        DemoAccounts.logout()
        assertEquals(DemoAccounts.Result.SUCCESS, DemoAccounts.login("member", "test"))
        assertEquals(Role.MODERATOR, DemoAccounts.role())
        assertFalse(DemoAccounts.moderate(mod.id, Action.BAN_PERMANENT))
        DemoAccounts.logout()
    }
}
