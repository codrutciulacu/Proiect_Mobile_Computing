package com.university.proiect.mobile.computing.data.remote

import com.university.proiect.mobile.computing.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.coroutines.CancellationException

/**
 * The single Supabase client of the app (#49).
 *
 * The project URL and the publishable key come from `local.properties` through [BuildConfig];
 * they are never committed. Secret (service-role) keys must never be used in the app.
 * The client is created on first use, so a build without configuration still starts.
 */
object SupabaseProvider {

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client: SupabaseClient by lazy {
        check(isConfigured) {
            "Supabase is not configured: add SUPABASE_URL and SUPABASE_ANON_KEY to local.properties"
        }
        createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY
        ) {
            install(Auth)
            install(Postgrest)
        }
    }

    /**
     * Makes one real request: signs in anonymously if there is no session yet and returns the
     * user id. Needs "Allow anonymous sign-ins" enabled in the Supabase dashboard.
     */
    suspend fun checkConnection(): Result<String> {
        if (!isConfigured) return Result.failure(IllegalStateException("Supabase is not configured"))
        return try {
            val auth = client.auth
            auth.awaitInitialization()
            if (auth.currentUserOrNull() == null) auth.signInAnonymously()
            Result.success(auth.currentUserOrNull()?.id ?: error("No user after sign-in"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
