package com.university.proiect.mobile.computing.data.auth

import android.content.Context
import androidx.core.content.edit

/** [LastUserStore] in SharedPreferences: survives restarts, deleted with the app's data. */
class SharedPrefsLastUserStore(context: Context) : LastUserStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun get(): String? = prefs.getString(KEY_LAST_USER_ID, null)

    override fun set(userId: String) = prefs.edit { putString(KEY_LAST_USER_ID, userId) }

    private companion object {
        const val PREFS_NAME = "account"
        const val KEY_LAST_USER_ID = "last_user_id"
    }
}
