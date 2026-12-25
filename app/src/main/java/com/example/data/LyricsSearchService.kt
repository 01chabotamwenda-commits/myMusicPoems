package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "LyricsSearchService"

data class LyricsSearchResult(
    val id: String,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Int,
    val plainLyrics: String,
    val source: String,
) {
    val formattedDuration: String
        get() {
            if (durationSeconds <= 0) return ""
            val mins = durationSeconds / 60
            val secs = durationSeconds % 60
            return String.format("%d:%02d", mins, secs)
        }
}

/**
 * Searches free, no-key public lyrics libraries (LRCLIB primary, lyrics.ovh fallback).
 */
class LyricsSearchService {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    suspend fun searchSongs(query: String, artistHint: String = ""): Result<List<LyricsSearchResult>> =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.length < 2) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter at least 2 characters to search for a song.")
                )
            }

            try {
                val combinedQuery = if (artistHint.isNotBlank() &&
                    !cleanQuery.contains(artistHint.trim(), ignoreCase = true)
                ) {
                    "$cleanQuery ${artistHint.trim()}"
                } else {
                    cleanQuery
                }

                val lrcResults = queryLrcLib(combinedQuery)
                if (lrcResults.isNotEmpty()) {
                    return@withContext Result.success(lrcResults)
                }

                // Fallback to lyrics.ovh when both title and artist are provided
                if (artistHint.isNotBlank()) {
                    val ovh = queryLyricsOvh(artist = artistHint.trim(), title = cleanQuery)
                    if (ovh != null) {
                        return@withContext Result.success(listOf(ovh))
                    }
                } else {
                    // Try splitting "title - artist" or "artist - title" if present
                    val parts = cleanQuery.split("-", "–", " by ", ignoreCase = true)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (parts.size == 2) {
                        val ovh = queryLyricsOvh(artist = parts[1], title = parts[0])
                            ?: queryLyricsOvh(artist = parts[0], title = parts[1])
                        if (ovh != null) {
                            return@withContext Result.success(listOf(ovh))
                        }
                    }
                }

                Result.success(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lyrics search failed", e)
                Result.failure(e)
            }
        }

    private fun queryLrcLib(query: String): List<LyricsSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://lrclib.net/api/search?q=$encoded"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CadencePoetryApp/1.0 (Android)")
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "LRCLIB returned HTTP ${response.code}")
                return emptyList()
            }
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()

            val array = JSONArray(body)
            val results = mutableListOf<LyricsSearchResult>()
            val seen = mutableSetOf<String>()

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optBoolean("instrumental", false)) continue
                val rawPlain = obj.optString("plainLyrics", "").trim()
                val lyrics = if (rawPlain.isNotBlank() && rawPlain != "null") {
                    rawPlain
                } else {
                    stripLrcTimestamps(obj.optString("syncedLyrics", ""))
                }
                if (lyrics.length < 20) continue

                val trackName = obj.optString("trackName", obj.optString("name", "")).trim()
                val artistName = obj.optString("artistName", "").trim()
                if (trackName.isBlank()) continue

                val dedupeKey = "${trackName.lowercase()}|${artistName.lowercase()}"
                if (!seen.add(dedupeKey)) continue

                results.add(
                    LyricsSearchResult(
                        id = "lrc_${obj.optLong("id", i.toLong())}",
                        trackName = trackName,
                        artistName = artistName,
                        albumName = obj.optString("albumName", "").trim(),
                        durationSeconds = obj.optDouble("duration", 0.0).toInt(),
                        plainLyrics = lyrics,
                        source = "LRCLIB",
                    )
                )
                if (results.size >= 8) break
            }
            return results
        }
    }

    private fun queryLyricsOvh(artist: String, title: String): LyricsSearchResult? {
        val encArtist = URLEncoder.encode(artist, "UTF-8").replace("+", "%20")
        val encTitle = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val url = "https://api.lyrics.ovh/v1/$encArtist/$encTitle"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CadencePoetryApp/1.0 (Android)")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return null
            val json = JSONObject(body)
            val lyrics = json.optString("lyrics", "").trim()
                .replace("\r\n", "\n")
            if (lyrics.length < 20) return null
            return LyricsSearchResult(
                id = "ovh_${artist.hashCode()}_${title.hashCode()}",
                trackName = title,
                artistName = artist,
                albumName = "",
                durationSeconds = 0,
                plainLyrics = lyrics,
                source = "lyrics.ovh",
            )
        }
    }

    private fun stripLrcTimestamps(synced: String): String {
        if (synced.isBlank() || synced == "null") return ""
        return synced.lines()
            .map { it.replace(Regex("^\\[\\d{1,2}:\\d{2}(?:\\.\\d{1,3})?]\\s*"), "").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
}
