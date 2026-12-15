package com.senk.bus.ai

/**
 * Typed failure for the AI screenshot flow. The UI maps [kind] (and optional HTTP details) to
 * localized messages, so the networking layer never contains user-facing copy.
 */
class AiException(
    val kind: Kind,
    val httpStatus: Int? = null,
    val detail: String? = null,
    cause: Throwable? = null,
) : Exception(detail ?: kind.name, cause) {

    enum class Kind {
        MISSING_SETTINGS,
        NETWORK,
        TIMEOUT,
        HTTP,
        INVALID_RESPONSE,
        IMAGE_UNREADABLE,
        UNKNOWN,
    }
}
