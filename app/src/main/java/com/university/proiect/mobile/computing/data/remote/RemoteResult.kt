package com.university.proiect.mobile.computing.data.remote

/** Result of a call to Supabase: the data, or a typed reason why it failed. */
sealed interface RemoteResult<out T> {
    data class Success<T>(val value: T) : RemoteResult<T>
    data class Failure(val error: RemoteError) : RemoteResult<Nothing>
}

/**
 * Why a remote call failed. [isRetryable] tells the sync worker (#26) whether trying
 * again later can help, or whether the change needs another fix first.
 */
sealed interface RemoteError {
    val isRetryable: Boolean

    /** SUPABASE_URL / SUPABASE_ANON_KEY missing from local.properties. */
    data object NotConfigured : RemoteError { override val isRetryable = false }

    /** No internet, timeout or the server could not be reached. */
    data object NoNetwork : RemoteError { override val isRetryable = true }

    /** No signed-in user (sign-in screen, #78), or the session was rejected. */
    data object NotSignedIn : RemoteError { override val isRetryable = false }

    /** Row Level Security refused the request (not the user's row). */
    data object Forbidden : RemoteError { override val isRetryable = false }

    /** The row points to a recipe that is not on the server yet (foreign key). */
    data object MissingReference : RemoteError { override val isRetryable = true }

    /**
     * Another row already uses this unique value, e.g. a meal in the same slot, or a second
     * review of the same recipe by the same user (#63).
     */
    data object Conflict : RemoteError { override val isRetryable = false }

    /**
     * The recipe is not on the server, is deleted, or the user cannot see it (private recipe
     * of someone else). Reviews (#63): the cache (#62) can drop the reviews of this recipe.
     */
    data object RecipeUnavailable : RemoteError { override val isRetryable = false }

    /** The review to edit is not on the server (deleted, or never uploaded). */
    data object ReviewNotFound : RemoteError { override val isRetryable = false }

    /** A value breaks a server rule (check constraint), e.g. a rating outside 1–5. */
    data object InvalidData : RemoteError { override val isRetryable = false }

    /** Error on the Supabase side (HTTP 5xx). */
    data class Server(val statusCode: Int) : RemoteError { override val isRetryable = true }

    /** Anything else; kept with its message for the logs. */
    data class Unknown(val message: String?) : RemoteError { override val isRetryable = false }
}
