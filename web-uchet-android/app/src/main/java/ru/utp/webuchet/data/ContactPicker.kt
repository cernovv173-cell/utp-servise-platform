package ru.utp.webuchet.data

import android.content.ContentResolver
import android.net.Uri
import android.provider.ContactsContract

data class PickedContact(val name: String, val phone: String)

/**
 * Reads only the phone-number row returned by Android's explicit phone-number picker. The
 * picker grants access to the selected URI, so the app never requests the broad READ_CONTACTS permission.
 */
fun readPickedContact(resolver: ContentResolver, uri: Uri): PickedContact? {
    if (uri.scheme == "tel") {
        val number = uri.schemeSpecificPart.orEmpty().trim()
        return number.takeIf(String::isNotBlank)?.let { PickedContact("", it) }
    }

    return runCatching {
        resolver.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val number = cursor.getString(0)?.trim().orEmpty()
            if (number.isBlank()) return@use null
            val name = cursor.getString(1)?.trim().orEmpty()
            PickedContact(name = name, phone = number)
        }
    }.getOrNull()
}
