package com.efira.app.modem

import com.efira.app.modem.qc.nrBandIn
import com.efira.app.modem.qc.nrBandsForArfcn
import java.util.IdentityHashMap

/**
 * Picks the band of NR cells the modem gives none for (most neighbours) when two bands hold the channel: n77/n78 at
 * 3.3–3.8 GHz, n257/n261 at 27.5–28.35 GHz, n257/n258 at 26.5–27.5 GHz. In order: the band RRC gave the frequency
 * ([frame]'s [NrFrame.ssbCarriers]: measurement objects, SIB4, configured cells), the band of a serving NR cell holding
 * the channel, then the country's band ([nrBandIn], by the SIM's MCC). Otherwise the cell keeps none and
 * [RadioCell.bandName] names the most common band. Without this, Verizon n261 neighbours showed as n257.
 */
fun ResolvedSim.withNrBands(frame: NrFrame?): ResolvedSim {
    // Called on every reading; most have no band-less NR cell, so nothing is allocated.
    if (sim.cells.none { it.rat == Rat.NR && it.band == null }) return this
    val serving = sim.cells.filter { it.rat == Rat.NR && it.role != CellRole.NEIGHBOUR }.mapNotNull { it.band }
    val mcc = sim.cells.firstNotNullOfOrNull { it.mcc?.toIntOrNull() }
    val told = frame?.ssbCarriers.orEmpty()
    val named = IdentityHashMap<RadioCell, RadioCell>()
    for (cell in sim.cells) {
        if (cell.rat != Rat.NR || cell.band != null) continue
        val arfcn = cell.arfcn?.toLong() ?: continue
        val holding = nrBandsForArfcn(arfcn)
        if (holding.size < 2) continue
        val band = told[arfcn]?.band?.takeIf { it in holding }
            ?: serving.firstOrNull { it in holding }
            ?: mcc?.let { nrBandIn(holding, it) }
            ?: continue
        named[cell] = cell.copy(band = band)
    }
    if (named.isEmpty()) return this
    fun ResolvedCell.renamed(): ResolvedCell = named[cell]?.let { ResolvedCell(it, azimuth, file) } ?: this
    return ResolvedSim(
        sim.copy(cells = sim.cells.map { named[it] ?: it }), operator, primary?.renamed(), secondary.map { it.renamed() }, neighbours.map { it.renamed() },
    )
}

/**
 * Marks NR-DC's secondary cell group among the SIM's NR carriers on SA ([com.efira.app.modem.qc.DiagNrCarrier.scg],
 * [com.efira.app.modem.qc.DiagNrCarrier.pscell]). Qualcomm names the group's carriers (B825's second list), MediaTek
 * only its SpCell, Shannon the group from its configurations but not the PSCell's PCI; so a carrier also counts as
 * the group's where it is a cell of the SCG RRC configured ([NrFrame.secondary]: PSCell, SCells), by PCI and SSB
 * channel where RRC gave one. The PSCell is the group's carrier matching the PCI of the SpCell set by RRC's sync,
 * and its SSB channel where the sync names one (the group's carriers may share a PCI); a Shannon PSCell with no PCI
 * yet takes the sync's, and a group carrier known by its DL channel takes RRC's SSB channel. Without RRC
 * (anonymized logs zero the SCG) only what the modem named stays marked. EN-DC's leg ([NrFrame.nrdc] false) is no
 * second NR group: nothing is marked from it.
 */
fun ResolvedSim.withPscell(frame: NrFrame?): ResolvedSim {
    val diag = sim.diag ?: return this
    val group = frame?.secondary?.takeIf { it.nrdc } ?: return this
    if (sim.mode != NetworkMode.NR_SA && primary?.cell?.rat != Rat.NR) return this
    fun com.efira.app.modem.qc.DiagNrCarrier.isCell(pci: Int?, ssb: Long?) = pci != null && this.pci == pci && (ssb == null || arfcn == ssb)
    /** Whether the carrier's bandwidth holds RRC's SSB channel (its own channel may be the DL centre). */
    fun com.efira.app.modem.qc.DiagNrCarrier.holds(ssb: Long?): Boolean {
        if (ssb == null || arfcn == ssb || dlArfcn == ssb) return true
        val width = bandwidthMhz ?: return false
        return kotlin.math.abs(nrArfcnMhz(ssb.toInt()) - nrArfcnMhz((dlArfcn ?: arfcn).toInt())) <= width / 2.0
    }
    val told = listOf(group.pci to group.ssbArfcn) + group.scells.values.map { it.pci to it.ssbArfcn }
    val grouped = diag.nr.map { c ->
        if (c.pcell == true) return@map c
        val cell = if (c.pscell && c.pci < 0) {
            (group.pci to group.ssbArfcn).takeIf { c.holds(it.second) }
        } else {
            told.firstOrNull { (pci, ssb) -> c.isCell(pci, ssb) || (c.scg && pci != null && c.pci == pci && c.holds(ssb)) }
        } ?: return@map c
        c.copy(scg = true, pci = cell.first ?: c.pci, arfcn = cell.second ?: c.arfcn)
    }
    val exact = grouped.indexOfFirst { it.scg && it.isCell(group.pci, group.ssbArfcn) }
    val at = if (exact >= 0) exact else grouped.indexOfFirst { it.scg && it.pscell && it.pci == group.pci }
    val nr = if (at < 0) grouped else grouped.mapIndexed { index, carrier ->
        when {
            index == at -> if (carrier.pscell) carrier else carrier.copy(pscell = true)
            carrier.pscell -> carrier.copy(pscell = false)
            else -> carrier
        }
    }
    // The serving cells follow a filled PCI or SSB channel, so the table can mark the PSCell.
    val renamed = diag.nr.zip(nr).filter { (old, new) -> old.pci != new.pci || old.arfcn != new.arfcn }
    fun RadioCell.renamed(): RadioCell {
        if (rat != Rat.NR || role != CellRole.SECONDARY) return this
        val (old, new) = renamed.firstOrNull { (old, _) -> arfcn?.toLong() == old.arfcn && pci == old.pci.takeIf { it >= 0 } } ?: return this
        return copy(pci = new.pci.takeIf { it >= 0 }, arfcn = new.arfcn.toInt())
    }
    val cells = sim.cells.map { it.renamed() }
    val second = secondary.map { resolved ->
        val cell = resolved.cell.renamed()
        if (cell === resolved.cell) resolved else ResolvedCell(cell, resolved.azimuth, resolved.file)
    }
    if (nr.indices.all { nr[it] === diag.nr[it] } && cells.indices.all { cells[it] === sim.cells[it] }) return this
    return ResolvedSim(sim.copy(cells = cells, diag = diag.copy(nr = nr)), operator, primary, second, neighbours)
}

/**
 * Marks each NR SCell's uplink as RRC configured it ([com.efira.app.modem.qc.DiagNrCarrier.ulConfigured] from
 * [NrDuplexing.uplink]), matched by PCI and SSB channel in either cell group. The modem's logs only say what a carrier
 * sent in a window, and held figures stay with a carrier while it is listed. A carrier RRC says nothing about keeps
 * null.
 */
fun ResolvedSim.withNrUplinks(frame: NrFrame?): ResolvedSim {
    val diag = sim.diag ?: return this
    val told = frame?.scells?.values.orEmpty() + frame?.secondary?.scells?.values.orEmpty()
    if (told.none { it.uplink != null }) return this
    val nr = diag.nr.map { c ->
        if (c.pcell == true || c.pscell) return@map c
        val uplink = told.firstOrNull { it.uplink != null && it.pci == c.pci && (it.ssbArfcn == null || it.ssbArfcn == c.arfcn) }?.uplink
        if (uplink == null || uplink == c.ulConfigured) c else c.copy(ulConfigured = uplink)
    }
    if (nr.indices.all { nr[it] === diag.nr[it] }) return this
    return ResolvedSim(sim.copy(diag = diag.copy(nr = nr)), operator, primary, secondary, neighbours)
}

/**
 * Gives each NR carrier the phone's maximum output power on its band from the SIM's last UE Capability Information
 * ([CapabilityBands.nrMaxPower]), which the power headroom is counted from. A band the capability left out keeps null.
 */
fun ResolvedSim.withNrMaxPower(bands: CapabilityBands?): ResolvedSim {
    val diag = sim.diag ?: return this
    val powers = bands?.nrMaxPower?.takeIf { it.isNotEmpty() } ?: return this
    val nr = diag.nr.map { c ->
        val power = (c.band ?: com.efira.app.modem.qc.nrBandForArfcn(c.arfcn))?.let(powers::get)
        if (power == null || power == c.ulMaxPower) c else c.copy(ulMaxPower = power)
    }
    if (nr.indices.all { nr[it] === diag.nr[it] }) return this
    return ResolvedSim(sim.copy(diag = diag.copy(nr = nr)), operator, primary, secondary, neighbours)
}

/**
 * Gives each NR carrier the network's limit on its transmit power ([com.efira.app.modem.qc.DiagNrCarrier.ulPowerLimit]):
 * the smaller of its cell's p-Max ([NrDuplexing.pMax]) and its cell group's ([NrFrame.groupPMax]), the cell matched as
 * in [withNrWidths]. A carrier RRC says nothing about keeps null.
 */
fun ResolvedSim.withNrPowerLimit(frame: NrFrame?): ResolvedSim {
    val diag = sim.diag ?: return this
    val limit = frame?.serving { cell, group -> listOfNotNull(cell.pMax, group.groupPMax).minOrNull() } ?: return this
    val nr = diag.nr.map { c ->
        val band = c.band ?: com.efira.app.modem.qc.nrBandForArfcn(c.arfcn)
        val dbm = limit(c.pci, c.arfcn, band, c.isMcgPcell())?.toDouble()
        if (dbm == null || dbm == c.ulPowerLimit) c else c.copy(ulPowerLimit = dbm)
    }
    if (nr.indices.all { nr[it] === diag.nr[it] }) return this
    return ResolvedSim(sim.copy(diag = diag.copy(nr = nr)), operator, primary, secondary, neighbours)
}

/** Whether a carrier is the MCG PCell: null where the modem did not say (Qualcomm without B823). */
private fun com.efira.app.modem.qc.DiagNrCarrier.isMcgPcell(): Boolean? = if (scg) false else pcell

/**
 * What [pick] gives for the serving cell of the frame (either group) that a carrier or cell is, found by PCI, SSB
 * channel, band and whether it is the MCG PCell ([primary]; null: not known). Cells [pick] gives nothing for are passed
 * over. A cell with the same PCI and SSB channel comes first; then one RRC gave no SSB channel for, matched by PCI.
 * The MCG PCell is such a cell (its SSB channel comes only with a sync, so it may be another cell's), and an SCell
 * can share its PCI on another channel (Jio n78: PCell 100 MHz, SCell 30 MHz, both PCI 302): a carrier known not to be
 * the PCell does not take the PCell's. Null when none gives anything.
 */
private fun <T : Any> NrFrame.serving(pick: (cell: NrDuplexing, group: NrFrame) -> T?): ((pci: Int?, ssb: Long?, band: Int?, primary: Boolean?) -> T?)? {
    class Told(val pci: Int?, val ssb: Long?, val band: Int?, val value: T, val primary: Boolean)
    val told = buildList {
        fun group(group: NrFrame, master: Boolean) {
            group.pcell?.let { cell -> pick(cell, group)?.let { add(Told(group.pci, group.ssbArfcn.takeIf { !master }, cell.band, it, primary = master)) } }
            for (cell in group.scells.values) {
                val pci = cell.pci ?: continue
                pick(cell, group)?.let { add(Told(pci, cell.ssbArfcn, cell.band, it, primary = false)) }
            }
        }
        group(this@serving, master = true)
        secondary?.let { group(it, master = false) }
    }
    if (told.isEmpty()) return null
    return { pci, ssb, band, primary ->
        fun Told.fits() = band == null || this.band == null || band == this.band
        (told.firstOrNull { t -> t.fits() && t.pci != null && t.pci == pci && t.ssb != null && t.ssb == ssb }
            ?: told.firstOrNull { t ->
                t.fits() && when {
                    t.pci != null -> t.pci == pci && t.ssb == null && !(t.primary && primary == false)
                    // SIB1 without a PCI (Shannon): only the MCG PCell, matched by band.
                    else -> primary == true && t.primary && band != null && band == t.band
                }
            })?.value
    }
}

/**
 * Replaces each NR serving carrier's width with the one RRC gave its cell ([frame]: SIB1, a sync, an SCell's
 * sCellConfigCommon): the carrier's width, not the BWP the phone is in. In idle an Exynos 5400 reports the initial
 * BWP: 60 MHz on O2.de's 70 MHz n78 (162 of 189 RBs), 20 on vodafone.de's 25 MHz n3 (106 of 133). SCells and PSCells
 * match by PCI and SSB channel; the PCell by PCI where the frame has one (Shannon's SIB1 has none) and by band, so a
 * SIB1 of another cell read while scanning is ignored, and never an SCell sharing its PCI ([serving]). The modem's
 * width stays where RRC gave none.
 */
fun ResolvedSim.withNrWidths(frame: NrFrame?): ResolvedSim {
    val width = frame?.serving { cell, _ -> cell.widthMhz } ?: return this
    val diag = sim.diag
    val nr = diag?.nr?.map { c ->
        val band = c.band ?: com.efira.app.modem.qc.nrBandForArfcn(c.arfcn)
        val mhz = width(c.pci, c.arfcn, band, c.isMcgPcell()) ?: return@map c
        if (mhz == c.bandwidthMhz) c else c.copy(bandwidthMhz = mhz)
    }
    val renamed = IdentityHashMap<RadioCell, RadioCell>()
    for (cell in sim.cells) {
        if (cell.rat != Rat.NR || cell.role == CellRole.NEIGHBOUR) continue
        val band = cell.band ?: cell.arfcn?.let { com.efira.app.modem.qc.nrBandForArfcn(it.toLong()) }
        // In SA the PCell is PRIMARY and its SCells SECONDARY; beside LTE the leg is SECONDARY, matched in its own group.
        val mhz = width(cell.pci, cell.arfcn?.toLong(), band, cell.role == CellRole.PRIMARY) ?: continue
        if (cell.bandwidthKhz != mhz * 1000) renamed[cell] = cell.copy(bandwidthKhz = mhz * 1000)
    }
    val carriersSame = nr == null || nr.indices.all { nr[it] === diag.nr[it] }
    if (carriersSame && renamed.isEmpty()) return this
    fun ResolvedCell.renamed(): ResolvedCell = renamed[cell]?.let { ResolvedCell(it, azimuth, file) } ?: this
    return ResolvedSim(
        sim.copy(cells = sim.cells.map { renamed[it] ?: it }, diag = if (carriersSame) diag else diag!!.copy(nr = nr!!)),
        operator, primary?.renamed(), secondary.map { it.renamed() }, neighbours.map { it.renamed() },
    )
}
