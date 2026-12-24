package com.example.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

/** Looks people up in the phone's own contacts. Nothing is stored or sent anywhere. */
object ContactsSearch {
  data class WaAction(val dataUri: Uri, val mime: String, val pkg: String)

  data class Hit(
    val id: Long,
    val name: String,
    val numbers: List<String>,
    val waCall: WaAction?,
    val waVideo: WaAction?,
    val waChat: WaAction?,
  )

  private const val WA_CALL = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
  private const val WA_VIDEO = "vnd.android.cursor.item/vnd.com.whatsapp.video.call"
  private const val WA_PROFILE = "vnd.android.cursor.item/vnd.com.whatsapp.profile"

  fun search(context: Context, query: String): List<Hit> {
    val q = query.trim()
    if (q.length < 2) return emptyList()
    val resolver = context.contentResolver
    val byId = LinkedHashMap<Long, Pair<String, MutableList<String>>>()
    try {
      resolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(
          ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
          ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
        arrayOf("%$q%"),
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
      )?.use { c ->
        while (c.moveToNext() && byId.size < 6) {
          val id = c.getLong(0)
          val entry = byId.getOrPut(id) { c.getString(1).orEmpty() to mutableListOf() }
          val number = c.getString(2).orEmpty().trim()
          if (number.isNotEmpty() && number.filter { it.isDigit() } !in entry.second.map { n -> n.filter { it.isDigit() } }) entry.second.add(number)
        }
      }
    } catch (_: SecurityException) {
      return emptyList()
    }
    return byId.map { (id, v) ->
      var call: WaAction? = null
      var video: WaAction? = null
      var chat: WaAction? = null
      try {
        resolver.query(
          ContactsContract.Data.CONTENT_URI,
          arrayOf(ContactsContract.Data._ID, ContactsContract.Data.MIMETYPE, ContactsContract.RawContacts.ACCOUNT_TYPE),
          "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} IN (?, ?, ?)",
          arrayOf(id.toString(), WA_CALL, WA_VIDEO, WA_PROFILE),
          null,
        )?.use { c ->
          while (c.moveToNext()) {
            val pkg = if (c.getString(2) == "com.whatsapp.w4b") "com.whatsapp.w4b" else "com.whatsapp"
            val action = WaAction(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, c.getLong(0)), c.getString(1), pkg)
            when (c.getString(1)) {
              WA_CALL -> if (call == null) call = action
              WA_VIDEO -> if (video == null) video = action
              WA_PROFILE -> if (chat == null) chat = action
            }
          }
        }
      } catch (_: Exception) {}
      Hit(id, v.first, v.second, call, video, chat)
    }
  }
}
