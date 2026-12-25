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
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.min

private const val TAG = "LyricsSearchService"
private const val STRONG_MATCH_TEXT_SCORE = 30

data class LyricsSearchResult(
    val id: String,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Int,
    val plainLyrics: String,
    val source: String,
    val previewUrl: String = "",
    val artworkUrl: String = "",
    val isLikelyOriginal: Boolean = true,
    val isRelatedFallback: Boolean = false,
) {
    val formattedDuration: String
        get() {
            if (durationSeconds <= 0) return ""
            val mins = durationSeconds / 60
            val secs = durationSeconds % 60
            return String.format(Locale.US, "%d:%02d", mins, secs)
        }
}

private val NON_ORIGINAL_KEYWORDS = listOf(
    "cover", "karaoke", "tribute", "instrumental", "remix", "sped up",
    "slowed", "reverb", "nightcore", "8-bit", "lullaby", "piano version",
    "acoustic cover", "made famous", "originally performed", "in the style of",
    "parody", "ringtone", "soundalike", "sound-alike", "workout", "gym mix",
    "vip mix", "club mix", "extended mix", "dub mix",
)

/**
 * Discovers songs with original recordings ranked first via the free iTunes Search API
 * (providing album artwork and 30-second audio previews), then fetches matching lyrics
 * from free no-key libraries (LRCLIB primary, lyrics.ovh fallback).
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
                    IllegalArgumentException("Type at least 2 characters to search.")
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

                // Primary: iTunes Search ranks original hits by the real artist first and provides previewUrl.
                val itunesResults = queryItunes(combinedQuery)
                if (itunesResults.isNotEmpty()) {
                    val ranked = rankOriginalFirst(itunesResults, combinedQuery)
                    return@withContext Result.success(ranked.take(10))
                }

                // Fallback: LRCLIB search if iTunes returns nothing or is unreachable.
                val lrcResults = queryLrcLib(combinedQuery)
                if (lrcResults.isNotEmpty()) {
                    val ranked = rankOriginalFirst(lrcResults, combinedQuery)
                    return@withContext Result.success(ranked.take(10))
                }

                if (artistHint.isNotBlank()) {
                    val ovh = queryLyricsOvh(artist = artistHint.trim(), title = cleanQuery)
                    if (ovh != null) return@withContext Result.success(listOf(ovh))
                } else {
                    val parts = cleanQuery.split("-", "–", " by ", ignoreCase = true)
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    if (parts.size == 2) {
                        val ovh = queryLyricsOvh(artist = parts[1], title = parts[0])
                            ?: queryLyricsOvh(artist = parts[0], title = parts[1])
                        if (ovh != null) return@withContext Result.success(listOf(ovh))
                    }
                }

                Result.success(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Song search failed", e)
                Result.failure(e)
            }
        }

    /**
     * Fetches full lyrics for a selected search result (used when coming from iTunes Search).
     */
    suspend fun fetchLyricsForSong(song: LyricsSearchResult): Result<String> =
        withContext(Dispatchers.IO) {
            if (song.plainLyrics.length >= 20) {
                return@withContext Result.success(song.plainLyrics)
            }

            try {
                // 1. Exact lookup on LRCLIB using artist + track + album + duration
                val exact = queryLrcLibGet(
                    artist = song.artistName,
                    title = song.trackName,
                    album = song.albumName,
                    durationSeconds = song.durationSeconds,
                )
                if (!exact.isNullOrBlank()) {
                    return@withContext Result.success(exact)
                }

                // 2. Clean title (strip parenthetical suffixes like "(Radio Edit)" or "- Single")
                val strippedTitle = cleanTrackTitle(song.trackName)
                if (strippedTitle != song.trackName) {
                    val exactClean = queryLrcLibGet(
                        artist = song.artistName,
                        title = strippedTitle,
                        album = "",
                        durationSeconds = song.durationSeconds,
                    )
                    if (!exactClean.isNullOrBlank()) {
                        return@withContext Result.success(exactClean)
                    }
                }

                // 3. Fuzzy search on LRCLIB matching artist and title
                val candidates = queryLrcLib("$strippedTitle ${song.artistName}")
                val best = candidates
                    .filter { matchesArtist(it.artistName, song.artistName) }
                    .minByOrNull {
                        if (song.durationSeconds > 0 && it.durationSeconds > 0) {
                            abs(it.durationSeconds - song.durationSeconds)
                        } else 999
                    }
                    ?: candidates.firstOrNull {
                        normalizeText(it.trackName) == normalizeText(strippedTitle) &&
                            matchesArtist(it.artistName, song.artistName)
                    }
                if (best != null && best.plainLyrics.length >= 20) {
                    return@withContext Result.success(best.plainLyrics)
                }

                // 4. Fallback to lyrics.ovh using exact original artist + title
                val ovh = queryLyricsOvh(song.artistName, strippedTitle)
                    ?: queryLyricsOvh(song.artistName, song.trackName)
                if (ovh != null && ovh.plainLyrics.length >= 20) {
                    return@withContext Result.success(ovh.plainLyrics)
                }

                Result.failure(
                    IllegalStateException("Couldn't find lyrics for \"${song.trackName}\" by ${song.artistName}. You can paste them below.")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Fetching lyrics failed for ${song.trackName}", e)
                Result.failure(e)
            }
        }

    private fun queryItunes(query: String): List<LyricsSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&entity=song&limit=25&media=music"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CadencePoetryApp/1.0 (Android)")
            .header("Accept", "application/json")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "iTunes returned HTTP ${response.code}")
                    return emptyList()
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()

                val root = JSONObject(body)
                val array = root.optJSONArray("results") ?: return emptyList()
                val results = mutableListOf<LyricsSearchResult>()
                val seen = mutableSetOf<String>()
                val userWantsRemix = userExplicitlyAskedForVariant(query)

                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val trackName = obj.optString("trackName", "").trim()
                    val artistName = obj.optString("artistName", "").trim()
                    if (trackName.isBlank() || artistName.isBlank()) continue

                    val albumName = obj.optString("collectionName", "").trim()
                    val durationSec = (obj.optLong("trackTimeMillis", 0L) / 1000L).toInt()
                    val previewUrl = obj.optString("previewUrl", "").trim()
                    val artworkUrl = obj.optString("artworkUrl100", "").trim()
                    val isLikelyOriginal = !looksLikeCoverOrVariant(trackName, artistName, albumName)

                    // Dedupe identical artist + cleaned track name (preferring non-single album or preview-enabled entry)
                    val dedupeKey = "${normalizeText(cleanTrackTitle(trackName))}|${normalizeText(artistName)}"
                    if (!seen.add(dedupeKey)) continue

                    // If user didn't search for karaoke/cover, still keep non-originals ranked at the bottom
                    if (!userWantsRemix && isKaraokeOnly(trackName, artistName, albumName)) continue

                    results.add(
                        LyricsSearchResult(
                            id = "itunes_${obj.optLong("trackId", i.toLong())}",
                            trackName = trackName,
                            artistName = artistName,
                            albumName = albumName,
                            durationSeconds = durationSec,
                            plainLyrics = "",
                            source = if (isLikelyOriginal) "Original" else "Version",
                            previewUrl = previewUrl,
                            artworkUrl = artworkUrl,
                            isLikelyOriginal = isLikelyOriginal,
                        )
                    )
                }
                results
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "iTunes query failed", e)
            emptyList()
        }
    }

    fun hasStrongMatch(items: List<LyricsSearchResult>, query: String): Boolean {
        val normQuery = normalizeText(query)
        if (normQuery.length < 2) return false
        return items.any { item ->
            !looksLikeCoverOrVariant(item.trackName, item.artistName, item.albumName) &&
                computeTextRelevanceScore(item, query) >= STRONG_MATCH_TEXT_SCORE
        }
    }

    fun rankAndTagForQuery(
        items: List<LyricsSearchResult>,
        rawQuery: String,
        markNonStrongAsRelated: Boolean = false,
    ): List<LyricsSearchResult> {
        val userWantsVariant = userExplicitlyAskedForVariant(rawQuery)
        val seen = mutableSetOf<String>()
        val deduped = items.filter { item ->
            val key = "${normalizeText(cleanTrackTitle(item.trackName))}|${normalizeText(item.artistName)}"
            seen.add(key)
        }

        return deduped.sortedWith(
            compareByDescending<LyricsSearchResult> { item ->
                val isVariant = looksLikeCoverOrVariant(item.trackName, item.artistName, item.albumName)
                var score = computeTextRelevanceScore(item, rawQuery)
                if (!userWantsVariant && !isVariant) score += 100
                if (item.previewUrl.isNotBlank()) score += 12
                if (!item.artistName.contains("/") &&
                    !item.artistName.contains("feat.", ignoreCase = true) &&
                    !item.artistName.contains("ft.", ignoreCase = true)
                ) {
                    score += 10
                }
                val normQuery = normalizeText(rawQuery)
                if (item.trackName.length <= normQuery.length + 6) score += 5
                score
            }
        ).map { item ->
            val isVariant = looksLikeCoverOrVariant(item.trackName, item.artistName, item.albumName)
            val isStrong = !isVariant && computeTextRelevanceScore(item, rawQuery) >= STRONG_MATCH_TEXT_SCORE
            item.copy(
                isLikelyOriginal = isStrong,
                isRelatedFallback = markNonStrongAsRelated && !isStrong,
            )
        }
    }

    private fun rankOriginalFirst(
        items: List<LyricsSearchResult>,
        query: String,
    ): List<LyricsSearchResult> = rankAndTagForQuery(items, query, markNonStrongAsRelated = false)

    private fun computeTextRelevanceScore(item: LyricsSearchResult, rawQuery: String): Int {
        val normQuery = normalizeText(rawQuery)
        val normTitle = normalizeText(cleanTrackTitle(item.trackName))
        val normArtist = normalizeText(item.artistName)
        if (normQuery.isEmpty()) return 0

        var score = 0
        when {
            normTitle == normQuery -> score += 60
            normTitle.startsWith(normQuery) -> score += 42
            normTitle.contains(normQuery) -> score += 32
        }

        // Phonetic match handles accents / dialect spellings (e.g., "fada" <-> "father")
        val phonQuery = phoneticNormalize(normQuery)
        val phonTitle = phoneticNormalize(normTitle)
        val phonArtist = phoneticNormalize(normArtist)
        if (score < 32 && phonQuery.length >= 3) {
            when {
                phonTitle == phonQuery -> score += 48
                phonTitle.startsWith(phonQuery) -> score += 36
                phonTitle.contains(phonQuery) -> score += 28
            }
        }

        // Boost exact/phonetic artist mention inside the query
        if (normArtist.length >= 3 && (normQuery.contains(normArtist) || phonQuery.contains(phonArtist))) {
            score += 45
        }

        // Token overlap (exact + phonetic + close edit distance for minor typos)
        val queryTokens = normQuery.split(' ').filter { it.length >= 2 }
        val candidateTokens = (normTitle.split(' ') + normArtist.split(' ')).filter { it.length >= 2 }
        if (queryTokens.isNotEmpty() && candidateTokens.isNotEmpty()) {
            var matched = 0
            for (qt in queryTokens) {
                val pqt = phoneticNormalize(qt)
                val hits = candidateTokens.any { ct ->
                    ct == qt ||
                        (qt.length >= 3 && phoneticNormalize(ct) == pqt) ||
                        (qt.length >= 4 && abs(ct.length - qt.length) <= 2 && editDistance(ct, qt) <= if (qt.length >= 7) 2 else 1)
                }
                if (hits) matched++
            }
            val ratio = matched.toFloat() / queryTokens.size.toFloat()
            if (ratio >= 0.99f) score += 40
            else if (ratio >= 0.6f) score += 24
            else if (matched > 0) score += 8
        }

        return score
    }

    private fun queryLrcLibGet(
        artist: String,
        title: String,
        album: String,
        durationSeconds: Int,
    ): String? {
        val params = buildList {
            add("artist_name=${URLEncoder.encode(artist, "UTF-8")}")
            add("track_name=${URLEncoder.encode(title, "UTF-8")}")
            if (album.isNotBlank()) add("album_name=${URLEncoder.encode(album, "UTF-8")}")
            if (durationSeconds > 0) add("duration=$durationSeconds")
        }.joinToString("&")

        val request = Request.Builder()
            .url("https://lrclib.net/api/get?$params")
            .header("User-Agent", "CadencePoetryApp/1.0 (Android)")
            .header("Accept", "application/json")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                extractLyricsFromLrcObj(JSONObject(body))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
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

        return try {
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
                    val lyrics = extractLyricsFromLrcObj(obj) ?: continue
                    val trackName = obj.optString("trackName", obj.optString("name", "")).trim()
                    val artistName = obj.optString("artistName", "").trim()
                    val albumName = obj.optString("albumName", "").trim()
                    if (trackName.isBlank()) continue

                    val dedupeKey = "${normalizeText(trackName)}|${normalizeText(artistName)}"
                    if (!seen.add(dedupeKey)) continue

                    results.add(
                        LyricsSearchResult(
                            id = "lrc_${obj.optLong("id", i.toLong())}",
                            trackName = trackName,
                            artistName = artistName,
                            albumName = albumName,
                            durationSeconds = obj.optDouble("duration", 0.0).toInt(),
                            plainLyrics = lyrics,
                            source = "Lyrics",
                            isLikelyOriginal = !looksLikeCoverOrVariant(trackName, artistName, albumName),
                        )
                    )
                    if (results.size >= 15) break
                }
                results
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "LRCLIB search failed", e)
            emptyList()
        }
    }

    private fun extractLyricsFromLrcObj(obj: JSONObject): String? {
        if (obj.optBoolean("instrumental", false)) return null
        val rawPlain = obj.optString("plainLyrics", "").trim()
        val lyrics = if (rawPlain.isNotBlank() && rawPlain != "null") {
            rawPlain
        } else {
            stripLrcTimestamps(obj.optString("syncedLyrics", ""))
        }
        return lyrics.takeIf { it.length >= 20 }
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

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val lyrics = json.optString("lyrics", "").trim().replace("\r\n", "\n")
                if (lyrics.length < 20) return null
                LyricsSearchResult(
                    id = "ovh_${artist.hashCode()}_${title.hashCode()}",
                    trackName = title,
                    artistName = artist,
                    albumName = "",
                    durationSeconds = 0,
                    plainLyrics = lyrics,
                    source = "Lyrics",
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun userExplicitlyAskedForVariant(query: String): Boolean {
        val q = query.lowercase()
        return NON_ORIGINAL_KEYWORDS.any { q.contains(it) }
    }

    private fun isKaraokeOnly(track: String, artist: String, album: String): Boolean {
        val combined = "$track $artist $album".lowercase()
        return combined.contains("karaoke") ||
            combined.contains("made famous") ||
            combined.contains("originally performed") ||
            combined.contains("tribute band") ||
            combined.contains("ringtone")
    }

    private fun looksLikeCoverOrVariant(track: String, artist: String, album: String): Boolean {
        val combined = "$track $artist $album".lowercase()
        return NON_ORIGINAL_KEYWORDS.any { combined.contains(it) }
    }

    private fun cleanTrackTitle(title: String): String =
        title.replace(Regex("\\s*\\((?:feat\\.|ft\\.|with |remaster|radio edit|single|album|bonus|deluxe|from ).*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+-\\s+(?:remaster|single|radio edit|live|acoustic|remix).*$", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { title }

    private fun matchesArtist(candidate: String, target: String): Boolean {
        val a = normalizeText(candidate)
        val b = normalizeText(target)
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.contains(b) || b.contains(a)
    }

    private fun normalizeText(input: String): String =
        input.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun phoneticNormalize(input: String): String {
        val cleaned = input.lowercase(Locale.US)
            .replace("ph", "f")
            .replace("th", "d")
            .replace("dh", "d")
            .replace("ck", "k")
            .replace("er", "a")
            .replace("or", "a")
        return cleaned.replace(Regex("([a-z])\\1+"), "$1")
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    private fun stripLrcTimestamps(synced: String): String {
        if (synced.isBlank() || synced == "null") return ""
        return synced.lines()
            .map { it.replace(Regex("^\\[\\d{1,2}:\\d{2}(?:\\.\\d{1,3})?]\\s*"), "").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
}
