package com.efira.app.modem

import org.json.JSONArray
import org.json.JSONObject

/**
 * Detection filters: rules the user sets (band / ARFCN range / PCI, per SIM slot and PLMN) that flag a carrier when
 * it is seen — camped on, added as an SCell, measured as a neighbour, or named by broadcast (SIB5/SIB24) or a
 * measurement object. A hit becomes a "Detect" event in the log timeline (recomputed on replay from the readings
 * and messages a normal log keeps, no raw DIAG needed), a journal line in the live log file, and optionally a
 * notification. Repeats are suppressed while the carrier stays present, and for a cooldown after it leaves.
 */
enum class DetectKind(val key: String) {
    PCELL("pcell"), SCELL("scell"), NEIGHBOUR("neighbour"),
    SIB5("sib5"), SIB24("sib24"), MEAS_OBJ("measObj"),
}

data class DetectRule(
    val id: Long,
    val name: String,
    val enabled: Boolean = true,
    /** SIM slot 0/1; null = either. */
    val slot: Int? = null,
    /** "440-10" style; null = any PLMN. */
    val plmn: String? = null,
    /** NR or LTE; null = either. */
    val rat: Rat? = null,
    val band: Int? = null,
    val arfcnMin: Int? = null,
    val arfcnMax: Int? = null,
    val pci: Int? = null,
    val kinds: Set<DetectKind> = DetectKind.entries.toSet(),
    val notify: Boolean = true,
    /** Minutes before the same carrier may flag again after leaving; 0 = as soon as it returns. */
    val cooldownMin: Int = 10,
) {
    fun matches(
        slot: Int, plmn: String?, rat: Rat, band: Int?, arfcn: Int?, pci: Int?, kind: DetectKind,
        /** Readings know their PLMN (or its absence); a named carrier doesn't, so PLMN only gates readings. */
        plmnStrict: Boolean = true,
    ): Boolean {
        if (!enabled || kind !in kinds) return false
        if (this.slot != null && this.slot != slot) return false
        if (this.plmn != null && (plmn != this.plmn) && (plmnStrict || plmn != null)) return false
        if (this.rat != null && this.rat != rat) return false
        if (this.band != null && !bandMatches(rat, band, arfcn)) return false
        if (arfcnMin != null && (arfcn == null || arfcn < arfcnMin)) return false
        if (arfcnMax != null && (arfcn == null || arfcn > arfcnMax)) return false
        if (this.pci != null && pci != this.pci) return false
        return true
    }

    /** The rule's band against a carrier: its stated band, else the bands its channel can belong to. */
    private fun bandMatches(rat: Rat, band: Int?, arfcn: Int?): Boolean {
        if (band != null) return band == this.band
        if (arfcn == null) return false
        return when (rat) {
            Rat.NR -> this.band in com.efira.app.modem.qc.nrBandsForArfcn(arfcn.toLong())
            Rat.LTE -> com.efira.app.modem.qc.lteBandForEarfcn(arfcn) == this.band
            else -> false
        }
    }

    /** One line for the settings list: "SIM1 · 440-10 · n257 · 2070015–2074983 · PCI 848". */
    fun summary(): String = listOfNotNull(
        slot?.let { "SIM${it + 1}" }, plmn,
        band?.let { if (rat == Rat.LTE) "B$it" else "n$it" } ?: rat?.label,
        when {
            arfcnMin != null && arfcnMax != null && arfcnMin != arfcnMax -> "$arfcnMin–$arfcnMax"
            arfcnMin != null -> "$arfcnMin"
            arfcnMax != null -> "≤$arfcnMax"
            else -> null
        },
        pci?.let { "PCI $it" },
    ).joinToString(" · ").ifEmpty { "—" }

    companion object {
        fun read(text: String?): List<DetectRule> = runCatching {
            val array = JSONArray(text ?: return emptyList())
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                DetectRule(
                    id = o.optLong("id", i.toLong()),
                    name = o.optString("name"),
                    enabled = o.optBoolean("enabled", true),
                    slot = o.optInt("slot", -1).takeIf { it >= 0 },
                    plmn = o.optString("plmn").ifEmpty { null },
                    rat = Rat.entries.firstOrNull { it.name == o.optString("rat") },
                    band = o.optInt("band", -1).takeIf { it > 0 },
                    arfcnMin = o.optInt("arfcnMin", -1).takeIf { it >= 0 },
                    arfcnMax = o.optInt("arfcnMax", -1).takeIf { it >= 0 },
                    pci = o.optInt("pci", -1).takeIf { it >= 0 },
                    kinds = o.optJSONArray("kinds")?.let { kinds ->
                        (0 until kinds.length()).mapNotNull { k -> DetectKind.entries.firstOrNull { it.key == kinds.optString(k) } }.toSet()
                    }?.takeIf { it.isNotEmpty() } ?: DetectKind.entries.toSet(),
                    notify = o.optBoolean("notify", true),
                    cooldownMin = o.optInt("cooldownMin", 10),
                )
            }
        }.getOrDefault(emptyList())

        fun write(rules: List<DetectRule>): String = JSONArray().apply {
            for (rule in rules) put(JSONObject().apply {
                put("id", rule.id); put("name", rule.name); put("enabled", rule.enabled)
                rule.slot?.let { put("slot", it) }
                rule.plmn?.let { put("plmn", it) }
                rule.rat?.let { put("rat", it.name) }
                rule.band?.let { put("band", it) }
                rule.arfcnMin?.let { put("arfcnMin", it) }
                rule.arfcnMax?.let { put("arfcnMax", it) }
                rule.pci?.let { put("pci", it) }
                put("kinds", JSONArray(rule.kinds.map { it.key }))
                put("notify", rule.notify); put("cooldownMin", rule.cooldownMin)
            })
        }.toString()
    }
}

/** The rules in force, set from Settings; the processor (live and replay alike) reads them from here. */
object DetectFilters {
    @Volatile var rules: List<DetectRule> = emptyList()
}

/** One flagged carrier. [detail] is the log line after "Detect: ". */
class Detection(val at: Long, val slot: Int, val rule: DetectRule, val kind: DetectKind, val detail: String)

/**
 * Edge-triggered matching with suppression: a carrier flags once when it appears, not again while it stays, and
 * not within the rule's cooldown after it leaves. Broadcast/measurement-object hits have no "present" span, so
 * they flag at most once per cooldown per carrier.
 */
class Detector(private val rules: () -> List<DetectRule>) {
    private data class Key(val rule: Long, val slot: Int, val kind: DetectKind, val rat: Rat, val arfcn: Int?, val pci: Int?)
    private val present = HashSet<Key>()
    private val lastFired = HashMap<Key, Long>()

    /** Carriers a reading shows, by role. Returns the new detections; [live] also returns them for notification. */
    @Synchronized
    fun onReading(snapshot: RadioSnapshot): List<Detection> {
        val active = rules().filter { it.enabled }
        if (active.isEmpty()) { present.clear(); return emptyList() }
        val now = snapshot.takenAt
        val seen = HashSet<Key>()
        val out = ArrayList<Detection>()
        for (sim in snapshot.sims) {
            val anchorPlmn = sim.primary?.let { plmnOf(it) }
            for (cell in sim.cells) {
                val kind = when (cell.role) {
                    CellRole.PRIMARY -> DetectKind.PCELL
                    CellRole.SECONDARY -> DetectKind.SCELL
                    CellRole.NEIGHBOUR -> DetectKind.NEIGHBOUR
                }
                val plmn = plmnOf(cell) ?: anchorPlmn
                for (rule in active) {
                    if (!rule.matches(sim.slot, plmn, cell.rat, cell.band, cell.arfcn, cell.pci, kind)) continue
                    val key = Key(rule.id, sim.slot, kind, cell.rat, cell.arfcn, cell.pci)
                    seen += key
                    if (key !in present && cooled(rule, key, now)) {
                        lastFired[key] = now
                        out += Detection(now, sim.slot, rule, kind, detail(rule, kind, cell.rat, cell.band, cell.arfcn, cell.pci, plmn, cell.rsrp))
                    }
                }
            }
        }
        present.retainAll(seen)
        present += seen
        return out
    }

    /** A carrier named by broadcast or a measurement object ([source] as MessageCarriers names it). */
    @Synchronized
    fun onNamed(at: Long, slot: Int, rat: Rat, band: Int?, bands: List<Int>, channel: Int, source: String): List<Detection> {
        val kind = when {
            source == "SIB5" -> DetectKind.SIB5
            source == "SIB24" || source == "SIB4" -> DetectKind.SIB24
            source.startsWith("Obj") -> DetectKind.MEAS_OBJ
            else -> return emptyList()
        }
        val out = ArrayList<Detection>()
        for (rule in rules()) {
            val bandHit = rule.band == null || band == rule.band || rule.band in bands
            if (!bandHit || !rule.matches(slot, null, rat, band, channel, null, kind, plmnStrict = false)) continue
            val key = Key(rule.id, slot, kind, rat, channel, null)
            if (cooled(rule, key, at)) {
                lastFired[key] = at
                out += Detection(at, slot, rule, kind, detail(rule, kind, rat, band, channel, null, null, null, source))
            }
        }
        return out
    }

    private fun cooled(rule: DetectRule, key: Key, now: Long): Boolean {
        val last = lastFired[key] ?: return true
        return now - last >= rule.cooldownMin.coerceAtLeast(0) * 60_000L
    }

    private fun plmnOf(cell: RadioCell): String? =
        if (cell.mcc != null && cell.mnc != null) "${cell.mcc}-${cell.mnc}" else null

    private fun detail(
        rule: DetectRule, kind: DetectKind, rat: Rat, band: Int?, arfcn: Int?, pci: Int?,
        plmn: String?, rsrp: Double?, source: String? = null,
    ): String = listOfNotNull(
        rule.name.ifEmpty { null },
        when (kind) {
            DetectKind.PCELL -> "PCell"; DetectKind.SCELL -> "SCell"; DetectKind.NEIGHBOUR -> "Neighbour"
            DetectKind.SIB5 -> "SIB5"; DetectKind.SIB24 -> source ?: "SIB24"; DetectKind.MEAS_OBJ -> source ?: "MeasObj"
        },
        band?.let { if (rat == Rat.LTE) "B$it" else "n$it" } ?: rat.label,
        arfcn?.toString(),
        pci?.let { "PCI $it" },
        plmn,
        rsrp?.let { "%.0f dBm".format(it) },
    ).joinToString(" · ")
}
