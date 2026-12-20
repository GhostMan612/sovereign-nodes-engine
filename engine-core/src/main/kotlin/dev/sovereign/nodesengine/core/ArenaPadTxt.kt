// UltraDooM Round5 lane03: bake-side capture+hash of community pad
// author txts. Base 0d7dac1, suite 453. Clean-room: this file holds
// hashes/names/sizes only — never txt content, never WAD payload, no
// BYO/import path. The catalogue pads ship txtSha256 = null on purpose
// (ArenaPad.kt); the ONLY way a pad bake passes is a verbatim author
// txt physically present at bake time, captured + hashed by the bake
// (tools-wad arenapad-gate --pad-txt, scripts/bake-pack.sh --pad-txt)
// and copied verbatim into the pack as pad-<padId>.txt (role pad-txt,
// manifest-hash-verified). A hash recorded in the catalogue alone is
// NOT enough: without captured evidence present at bake, every pad
// denies. Fail-closed on missing/duplicate/undeclared/malformed
// evidence and on any mismatch with a catalogue-pinned hash.
package dev.sovereign.nodesengine.core

import java.security.MessageDigest

/** Bake-side evidence that one pad's verbatim author txt was present
 *  and hashed. [txtFileName] is the basename as supplied by the
 *  operator at bake time (no directory, never invented here — no txt
 *  filename is documented in-repo, so the bake takes an explicit
 *  per-pad path); [sha256] is over the exact bytes that will be
 *  copied into the pack; [sizeBytes] is their length. Content itself
 *  never enters git or this object. */
data class PadTxtEvidence(
    val padId: String,
    val txtFileName: String,
    val sha256: String,
    val sizeBytes: Long,
)

object PadTxt {
    /** Author txts are small; anything larger is the wrong file. */
    const val MAX_TXT_BYTES: Long = 1024L * 1024L

    private val SHA256_RE = Regex("^[0-9a-f]{64}$")
    private val PAD_ID_RE = Regex("^[a-z0-9][a-z0-9-]*$")

    /** Pack asset name for a pad's verbatim txt (role "pad-txt"). */
    fun packName(padId: String): String = "pad-$padId.txt"

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /** Byte-shape validity of a captured/packed author txt; error
     *  or null. Shared by bake capture (tools-wad) and pack load
     *  (game/PackLoader) so a txt the bake would deny can never ride
     *  a hand-assembled pack either. Content is not judged beyond
     *  shape: empty, oversize, NUL-bearing (binary / UTF-16 / a
     *  renamed WAD), and whitespace-only files are not a verbatim
     *  author txt. High bytes (DOS-era CP437 art) pass untouched. */
    fun txtBytesError(bytes: ByteArray): String? = when {
        bytes.isEmpty() -> "author txt is empty"
        bytes.size.toLong() > MAX_TXT_BYTES ->
            "author txt ${bytes.size} bytes > cap $MAX_TXT_BYTES (wrong file?)"
        bytes.any { it == 0.toByte() } ->
            "author txt contains NUL bytes (binary/wrong file?)"
        bytes.all { it == ' '.code.toByte() || it == '\t'.code.toByte() ||
            it == '\r'.code.toByte() || it == '\n'.code.toByte() ||
            it == 0x0B.toByte() || it == 0x0C.toByte() } ->
            "author txt is whitespace only (no author text)"
        else -> null
    }

    /** Structural validity of one evidence record; error or null. */
    fun evidenceError(ev: PadTxtEvidence): String? = when {
        !PAD_ID_RE.matches(ev.padId) -> "bad pad id '${ev.padId}'"
        ev.txtFileName.isBlank() ||
            ev.txtFileName.contains('/') || ev.txtFileName.contains('\\') ||
            ev.txtFileName.any { it.code < 0x20 || it.code == 0x7F } ->
            "txt file name must be a plain basename: '${ev.txtFileName}'"
        ev.txtFileName.startsWith(".") ->
            "txt file name must not be hidden/dotfile: '${ev.txtFileName}'"
        !ev.txtFileName.endsWith(".txt", ignoreCase = true) ->
            "author txt must be a .txt file: '${ev.txtFileName}'"
        !SHA256_RE.matches(ev.sha256) ->
            "txt sha256 must be 64 lowercase hex"
        ev.sizeBytes <= 0L -> "author txt is empty"
        ev.sizeBytes > MAX_TXT_BYTES ->
            "author txt ${ev.sizeBytes} bytes > cap $MAX_TXT_BYTES (wrong file?)"
        else -> null
    }
}

/** The pad as it may bake: catalogue def with the captured txt hash
 *  bound into its plaque. Null = evidence unusable for this pad
 *  (malformed, wrong pad, or mismatch with a catalogue-pinned hash —
 *  a swapped txt can never ride a pinned plaque). */
fun padWithCapturedTxt(pad: PadDef, ev: PadTxtEvidence): PadDef? {
    if (ev.padId != pad.padId) return null
    if (PadTxt.evidenceError(ev) != null) return null
    val pinned = pad.plaque.txtSha256
    if (pinned != null && pinned != ev.sha256) return null
    return pad.copy(plaque = pad.plaque.copy(txtSha256 = ev.sha256))
}

/**
 * Bake gate with captured txt evidence — the production bake path.
 * Denial reasons, empty = bake may proceed. Rules, all fail-closed:
 *  - unknown or duplicate declared pad id denies;
 *  - evidence for an undeclared pad denies (never silently ignored:
 *    a txt captured for a pad not in the pack is a bake mistake);
 *  - duplicate evidence for one pad denies;
 *  - a declared pad with NO captured evidence denies, even if the
 *    catalogue one day pins a hash — the hashed txt must be present
 *    at bake and copied into the pack, not merely remembered;
 *  - malformed evidence or pinned-hash mismatch denies;
 *  - one txt hash claimed for two different pads denies (the same
 *    verbatim txt cannot be two WADs' author txt; a swapped or
 *    copy-pasted --pad-txt must not arm both pads);
 *  - otherwise permissionGate decides on the captured pad, so
 *    PERSONAL_ONLY still denies distributable extraction and an
 *    unchosen (TBD) arena still denies every build, hashed or not.
 * No pads + no evidence = pass (pad-free packs unaffected).
 */
fun arenaPadBakeDenials(
    padIds: List<String>,
    build: BuildKind,
    evidence: List<PadTxtEvidence>,
): List<String> {
    val denials = mutableListOf<String>()
    val declared = padIds.toSet()
    if (declared.size != padIds.size)
        denials += "duplicate pad id declared: " +
            padIds.groupBy { it }.filterValues { it.size > 1 }.keys.sorted()
    for (id in padIds.distinct()) {
        if (id !in ArenaPadProduction.knownPads)
            denials += "$id: unknown pad id (fail-closed)"
    }
    // Same hash under two pad ids: at most one can be that WAD's
    // verbatim txt. Deny both rather than guess which.
    for ((sha, evs) in evidence.groupBy { it.sha256 }) {
        val pads = evs.map { it.padId }.distinct()
        if (pads.size > 1)
            denials += "same captured txt sha256 claimed for multiple pads " +
                "${pads.sorted()} (swapped/shared txt; fail-closed)"
    }
    val byPad = evidence.groupBy { it.padId }
    for ((padId, evs) in byPad) {
        if (evs.size > 1) denials += "$padId: duplicate captured txt evidence"
        if (padId !in declared)
            denials += "$padId: captured txt for undeclared pad (fail-closed)"
    }
    for (id in padIds.distinct()) {
        val pad = ArenaPadProduction.knownPads[id] ?: continue
        val ev = byPad[id]?.singleOrNull()
        if (ev == null) {
            if (byPad[id].isNullOrEmpty())
                denials += "$id: verbatim author txt not captured at bake " +
                    "(--pad-txt $id=<author.txt> required; hashed txt must be present)"
            continue // duplicate-evidence denial already recorded
        }
        PadTxt.evidenceError(ev)?.let {
            denials += "$id: captured txt invalid: $it"; continue
        }
        val captured = padWithCapturedTxt(pad, ev)
        if (captured == null) {
            denials += "$id: captured txt hash does not match catalogue-pinned txtSha256"
            continue
        }
        val (ok, why) = permissionGate(captured, build, extractsMap = true)
        if (!ok) denials += "$id: $why"
    }
    return denials
}
