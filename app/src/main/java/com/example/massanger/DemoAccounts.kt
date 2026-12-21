package com.example.massanger

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal fun String.loginFromEmail(): String = substringBefore('@')

internal fun String.normalizedLoginQuery(): String = trim().removePrefix("@").trim().lowercase()

internal data class UserProfile(
    val email: String,
    val nickname: String = email.loginFromEmail(),
    val phone: String = "",
    val avatar: ByteArray? = null
)

internal enum class Role(val level: Int) { USER(0), MODERATOR(1), ADMIN(2) }

internal data class Account(
    val profile: UserProfile,
    val salt: ByteArray,
    val hash: ByteArray,
    val algorithm: String,
    val id: String = java.util.UUID.randomUUID().toString(),
    val role: Role = Role.USER,
    val blockedUntil: Long = 0L
)

internal data class Member(val id: String, val name: String, val role: Role, val blocked: Boolean)
internal enum class Action { BAN_DAY, BAN_PERMANENT, UNBAN, MAKE_USER, MAKE_MODERATOR, MAKE_ADMIN }

internal interface AccountStore {
    fun read(): List<Account>
    fun write(accounts: List<Account>)
}

internal object DemoAccounts {
    private var accounts = emptyList<Account>()
    private var store: AccountStore? = null
    private var algorithm = "PBKDF2WithHmacSHA256"
    @Volatile var current: UserProfile? = null
        private set

    @Synchronized fun open(storage: AccountStore, defaultAlgorithm: String) {
        if (store != null) return
        accounts = storage.read()
        algorithm = defaultAlgorithm
        store = storage
    }

    private fun commit(updated: List<Account>) {
        store?.write(updated)
        accounts = updated
    }

    private fun hash(password: String, salt: ByteArray, method: String): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        return try {
            SecretKeyFactory.getInstance(method).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    @Synchronized fun register(email: String, password: String): Boolean {
        val address = email.lowercase()
        if (accounts.any { it.profile.email == address }) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        commit(accounts + Account(UserProfile(address), salt, hash(password, salt, algorithm), algorithm))
        return true
    }

    enum class Result { SUCCESS, INVALID, NEED_EMAIL, BLOCKED }

    @Synchronized fun login(identity: String, password: String): Result {
        val input = identity.normalizedLoginQuery()
        if (input.isEmpty()) return Result.INVALID
        val matches = accounts.filter {
            val email = it.profile.email
            if ('@' in input) email == input else email.loginFromEmail() == input
        }
        if (matches.size > 1) return Result.NEED_EMAIL
        val account = matches.firstOrNull() ?: return Result.INVALID
        if (!MessageDigest.isEqual(account.hash, hash(password, account.salt, account.algorithm))) {
            return Result.INVALID
        }
        if (account.blockedUntil > System.currentTimeMillis()) return Result.BLOCKED
        current = account.profile
        return Result.SUCCESS
    }

    @Synchronized fun update(original: UserProfile, updated: UserProfile): Boolean {
        check(current === original)
        val profile = updated.copy(email = updated.email.trim().lowercase())
        if (accounts.any { it.profile !== original && it.profile.email == profile.email }) return false
        commit(accounts.map { if (it.profile === original) it.copy(profile = profile) else it })
        current = profile
        return true
    }

    private fun active() = accounts.firstOrNull { it.profile === current }

    @Synchronized fun currentAccountId(): String? = active()?.id

    @Synchronized fun role() = active()?.role ?: Role.USER

    @Synchronized fun members(): List<Member> {
        val actor = active() ?: return emptyList()
        return accounts.filter { it.role.level < actor.role.level }.map {
            Member(it.id, it.profile.nickname, it.role, it.blockedUntil > System.currentTimeMillis())
        }
    }

    @Synchronized fun moderate(id: String, action: Action): Boolean {
        val actor = active() ?: return false
        val target = accounts.firstOrNull { it.id == id } ?: return false
        if (actor.role.level <= target.role.level) return false
        val now = System.currentTimeMillis()
        val updated = when (action) {
            Action.BAN_DAY -> {
                if (target.blockedUntil > now) return false
                target.copy(blockedUntil = now + 86_400_000L)
            }
            Action.BAN_PERMANENT -> target.copy(blockedUntil = Long.MAX_VALUE)
            Action.UNBAN -> target.copy(blockedUntil = 0L)
            else -> {
                if (actor.role != Role.ADMIN || target.blockedUntil > now) return false
                val role = when (action) {
                    Action.MAKE_ADMIN -> Role.ADMIN
                    Action.MAKE_MODERATOR -> Role.MODERATOR
                    else -> Role.USER
                }
                target.copy(role = role)
            }
        }
        commit(accounts.map { if (it.id == id) updated else it })
        return true
    }

    @Synchronized fun logout() {
        current = null
    }
}
