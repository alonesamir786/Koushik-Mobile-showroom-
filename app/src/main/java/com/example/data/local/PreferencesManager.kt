package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.kmsPrefs by preferencesDataStore(name = "koushik_prefs")

data class StoredSession(
  val userId: String?,
  val token: String?,
  val rememberMe: Boolean,
  val lastUserId: String
)

class PreferencesManager(private val context: Context) {
  private object Keys {
    val LANGUAGE = stringPreferencesKey("language_code")
    val SESSION_USER_ID = stringPreferencesKey("session_user_id")
    val SESSION_TOKEN = stringPreferencesKey("session_token")
    val REMEMBER_ME = booleanPreferencesKey("remember_me")
    val LAST_USER_ID = stringPreferencesKey("last_user_id")
  }

  val languageFlow: Flow<AppLanguage> =
    context.kmsPrefs.data.map { prefs ->
      AppLanguage.fromCode(prefs[Keys.LANGUAGE] ?: "en")
    }

  suspend fun setLanguage(language: AppLanguage) {
    context.kmsPrefs.edit { it[Keys.LANGUAGE] = language.code }
  }

  suspend fun saveSession(userId: String, token: String, rememberMe: Boolean) {
    context.kmsPrefs.edit {
      it[Keys.SESSION_USER_ID] = userId
      it[Keys.SESSION_TOKEN] = token
      it[Keys.REMEMBER_ME] = rememberMe
      it[Keys.LAST_USER_ID] = if (rememberMe) userId else ""
    }
  }

  suspend fun loadSession(): StoredSession {
    val prefs = context.kmsPrefs.data.first()
    return StoredSession(
      userId = prefs[Keys.SESSION_USER_ID],
      token = prefs[Keys.SESSION_TOKEN],
      rememberMe = prefs[Keys.REMEMBER_ME] ?: false,
      lastUserId = prefs[Keys.LAST_USER_ID] ?: ""
    )
  }

  suspend fun clearSession() {
    context.kmsPrefs.edit {
      it.remove(Keys.SESSION_USER_ID)
      it.remove(Keys.SESSION_TOKEN)
    }
  }
}
