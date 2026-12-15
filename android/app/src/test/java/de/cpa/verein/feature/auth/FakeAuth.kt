package de.cpa.verein.feature.auth

import de.cpa.verein.core.auth.AuthGateway
import de.cpa.verein.core.auth.AuthResult

class FakeAuth(
    var result: AuthResult = AuthResult.Success,
) : AuthGateway {
    val logins = mutableListOf<Pair<String, String>>()
    val redeems = mutableListOf<Triple<String, String, String>>()

    override suspend fun restoreSession() = Unit

    override suspend fun login(
        email: String,
        password: String,
    ): AuthResult {
        logins += email to password
        return result
    }

    override suspend fun redeem(
        code: String,
        email: String,
        password: String,
    ): AuthResult {
        redeems += Triple(code, email, password)
        return result
    }

    val guestRegistrations = mutableListOf<List<String>>()

    override suspend fun registerGuest(
        code: String,
        name: String,
        email: String,
        password: String,
    ): AuthResult {
        guestRegistrations += listOf(code, name, email, password)
        return result
    }

    override suspend fun logout() = Unit

    var refreshes = 0

    override suspend fun refreshMe() {
        refreshes++
    }

    val nameChanges = mutableListOf<String>()
    val passwordChanges = mutableListOf<Pair<String, String>>()

    override suspend fun updateDisplayName(name: String): AuthResult {
        nameChanges += name
        return result
    }

    override suspend fun changePassword(
        current: String,
        new: String,
    ): AuthResult {
        passwordChanges += current to new
        return result
    }
}
