package com.example.massanger

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class SampleAccountsTest {
    @Test fun demoCredentialsMatchDebugFixtures() {
        val fixtures = sampleAccounts()
        assertEquals(listOf(Role.ADMIN, Role.MODERATOR, Role.USER), fixtures.map { it.role })
        val passwords = listOf("5a7268266d224359", "8f38c13116484e54", "4875ee5a618a42e9")
        fixtures.forEachIndexed { index, account ->
            val spec = PBEKeySpec(passwords[index].toCharArray(), account.salt, 600_000, 256)
            assertArrayEquals(account.hash, SecretKeyFactory.getInstance(account.algorithm).generateSecret(spec).encoded)
        }
    }
}
