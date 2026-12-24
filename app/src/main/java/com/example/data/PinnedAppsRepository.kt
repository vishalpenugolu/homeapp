package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class PinResult {
  Pinned,
  Unpinned,
  Full,
}

/** Remembers which apps are pinned on the home screen (up to [MAX_PINS], in the order pinned). */
class PinnedAppsRepository(context: Context, store: String = "launcher_pins") {
  private val prefs = context.getSharedPreferences(store, Context.MODE_PRIVATE)

  private val _pinned = MutableStateFlow(parse(prefs.getString(KEY, "").orEmpty()))
  val pinned: StateFlow<List<String>> = _pinned.asStateFlow()

  fun toggle(packageName: String): PinResult {
    val (updated, result) = toggled(_pinned.value, packageName)
    if (result != PinResult.Full) save(updated)
    return result
  }

  /** Moves a pinned app up (-1) or down (+1) in the list. */
  fun move(packageName: String, delta: Int) {
    val list = _pinned.value.toMutableList()
    val i = list.indexOf(packageName)
    val j = i + delta
    if (i < 0 || j !in list.indices) return
    java.util.Collections.swap(list, i, j)
    save(list)
  }

  fun unpin(packageName: String) {
    save(_pinned.value.filter { it != packageName })
  }

  /** Forgets pinned apps that are no longer installed. */
  fun retainOnly(installed: Set<String>) {
    val kept = _pinned.value.filter { it in installed }
    if (kept != _pinned.value) save(kept)
  }

  private fun save(list: List<String>) {
    _pinned.value = list
    prefs.edit().putString(KEY, list.joinToString(SEPARATOR)).apply()
  }

  companion object {
    const val MAX_PINS = 4
    private const val KEY = "pinned"
    private const val SEPARATOR = ","

    fun parse(raw: String): List<String> =
      raw.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_PINS)

    fun toggled(current: List<String>, packageName: String): Pair<List<String>, PinResult> =
      when {
        packageName in current -> current.filter { it != packageName } to PinResult.Unpinned
        current.size >= MAX_PINS -> current to PinResult.Full
        else -> (current + packageName) to PinResult.Pinned
      }
  }
}
