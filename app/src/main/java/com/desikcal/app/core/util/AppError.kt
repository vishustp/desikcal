package com.desikcal.app.core.util

sealed class AppError(
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause) {

    data object Unauthenticated : AppError("Please sign in to continue.")

    data class QuotaExceeded(
        override val message: String =
            "Daily AI scan limit reached. Try again tomorrow or log manually."
    ) : AppError(message)

    data object Offline : AppError(
        "No internet connection. Please check your network and try again."
    )

    data class ServerError(
        override val message: String = "Something went wrong on our end. Please try again.",
        override val cause: Throwable? = null
    ) : AppError(message, cause)

    data object NonFoodPhoto : AppError(
        "No food detected in this photo. Please try another photo or log manually."
    )

    data class Unknown(
        override val message: String = "An unexpected error occurred.",
        override val cause: Throwable? = null
    ) : AppError(message, cause)
}
