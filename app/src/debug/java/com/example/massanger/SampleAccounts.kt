package com.example.massanger

// Only debug builds include the offline demonstration accounts.
internal fun sampleAccounts(): List<Account> = listOf(
    Account(
        UserProfile("admin@example.com"),
        "196b99ed37843a48829f7bba8b69058c".hexToByteArray(),
        "0d17b0f7399213c3fe4f31d98e51bf4d46a30a3c9756c10a983e4606a708256b".hexToByteArray(),
        "PBKDF2WithHmacSHA1",
        role = Role.ADMIN
    ),
    Account(
        UserProfile("moderator@example.com"),
        "7a06cc7e3256524aac155ef33bb0155a".hexToByteArray(),
        "65eb199dd3c7d9d978f1140b259390abaf1bf077c63d0970c76c0b265cf2e73a".hexToByteArray(),
        "PBKDF2WithHmacSHA1",
        role = Role.MODERATOR
    ),
    Account(
        UserProfile("user@example.com"),
        "d616047d165f924ab9e43b012bcad1bf".hexToByteArray(),
        "65967cdf0b786708f24e3bf74d17917e7fb00e8c09b60413257cc294763f3d92".hexToByteArray(),
        "PBKDF2WithHmacSHA1",
        role = Role.USER
    )
)
