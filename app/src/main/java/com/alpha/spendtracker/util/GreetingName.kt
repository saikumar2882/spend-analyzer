package com.alpha.spendtracker.util

/**
 * The name Spendly greets the user by: their profile display name, otherwise their email handle
 * tidied into words ("ravi.kumar_92@…" → "Ravi Kumar 92"), otherwise null. Email sign-ups have no
 * display name until they set one, so without the handle they would only ever see "Welcome".
 */
fun greetingName(displayName: String?, email: String?): String? {
    displayName?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val handle = email?.substringBefore('@')?.trim().orEmpty()
    return handle.split('.', '_', '-')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
        .takeIf { it.isNotEmpty() }
}
