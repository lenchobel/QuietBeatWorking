package io.github.lenchobel.beatveil.core

/**
 * Decides whether a snapshot is an ad. Pure Kotlin so it can be unit tested.
 *
 * Rules, strongest first:
 * 1. The standard ad flag is set.
 * 2. The media id starts with a known ad prefix.
 * 3. The title matches a keyword (and the artist matches, when the profile asks for it).
 */
object AdDetector {
    data class Result(val verdict: Verdict, val reason: String)

    private val explicitAdMarkers = listOf("Advertisement", "Spotify Ad", "Audio Ad")

    fun judge(s: Snapshot, p: AppProfile): Result {
        val flag = s.adFlag
        if (p.useAdFlag && flag != null && flag != 0L) {
            return Result(Verdict.AD, "ad flag is $flag")
        }

        val id = s.mediaId?.trim()?.lowercase()
        if (!id.isNullOrEmpty()) {
            for (prefix in p.idPrefixes) {
                val wanted = prefix.trim().lowercase()
                if (wanted.isNotEmpty() && id.startsWith(wanted)) {
                    return Result(Verdict.AD, "media id starts with $prefix")
                }
            }
        }

        if (titleMatches(s.title, p.titleKeywords)) {
            if (artistMatches(s.artist, p.artistKeywords)) {
                return Result(Verdict.AD, "title looks like an ad title")
            }
            if (!isTrackId(id) && (id.isNullOrEmpty() || s.canSkipNext == false)) {
                return Result(Verdict.AD, "ad title on non-track session")
            }
        }

        if (p.titleKeywords.isNotEmpty() && !isTrackId(id)) {
            if (titleMatches(s.artist, explicitAdMarkers) || titleMatches(s.album, explicitAdMarkers)) {
                return Result(Verdict.AD, "artist or album says advertisement")
            }
        }

        val noInfo = s.mediaId.isNullOrBlank() &&
            s.title.isNullOrBlank() &&
            s.artist.isNullOrBlank() &&
            s.album.isNullOrBlank() &&
            s.adFlag == null
        if (noInfo) return Result(Verdict.UNSURE, "no metadata yet")
        return Result(Verdict.NOT_AD, "no ad signal")
    }

    private fun isTrackId(normalizedId: String?): Boolean {
        if (normalizedId.isNullOrEmpty()) return false
        return normalizedId.contains(":track:") || normalizedId.contains(":episode:")
    }

    /**
     * Exact match, or the keyword followed by something that is not a letter or digit,
     * for example "Advertisement • 1 of 3". "Advertisements" does not match.
     */
    fun titleMatches(title: String?, keywords: List<String>): Boolean {
        if (title.isNullOrBlank()) return false
        val t = normalize(title)
        for (keyword in keywords) {
            val k = normalize(keyword)
            if (k.isEmpty()) continue
            if (t == k) return true
            if (t.startsWith(k) && t.length > k.length && !t[k.length].isLetterOrDigit()) return true
        }
        return false
    }

    fun artistMatches(artist: String?, keywords: List<String>): Boolean {
        if (keywords.isEmpty()) return true
        if (artist.isNullOrBlank()) return true
        val a = normalize(artist)
        return keywords.any { normalize(it) == a }
    }

    private fun normalize(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), " ")
}
