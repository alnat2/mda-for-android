package com.mda.app.data.repository

import com.mda.app.data.model.User
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.network.PersistentCookieJar
import com.mda.app.data.preferences.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthState {
    data object Loading : AuthState
    data class Error(val message: String) : AuthState
    data object SetupRequired : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(val user: User) : AuthState
}

@Singleton
class AuthRepository @Inject constructor(
    private val api: MdaApiClient,
    private val cookieJar: PersistentCookieJar,
    private val preferences: AppPreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    init {
        scope.launch {
            api.unauthorizedEvents.collect {
                if (_authState.value is AuthState.Authenticated) {
                    cookieJar.clear()
                    _authState.value = AuthState.Unauthenticated
                }
            }
        }
    }

    suspend fun checkSession() {
        _authState.value = AuthState.Loading
        runCatching { api.getSession() }
            .onSuccess { session ->
                _authState.value = when {
                    session.authenticated && session.user != null -> AuthState.Authenticated(session.user)
                    session.setupRequired -> AuthState.SetupRequired
                    else -> AuthState.Unauthenticated
                }
            }
            .onFailure { err ->
                _authState.value = AuthState.Error(err.message ?: "Unable to connect to server")
            }
    }

    suspend fun register(username: String, password: String): Result<User> =
        runCatching { api.register(username.trim(), password) }
            .onSuccess { user -> _authState.value = AuthState.Authenticated(user) }

    suspend fun login(username: String, password: String): Result<User> =
        runCatching { api.login(username.trim(), password) }
            .onSuccess { user -> _authState.value = AuthState.Authenticated(user) }

    suspend fun logout() {
        runCatching { api.logout() }
        cookieJar.clear()
        preferences.clearPendingProgress()
        _authState.value = AuthState.Unauthenticated
    }
}
