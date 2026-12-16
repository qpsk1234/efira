package com.efira.app.modem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Picks the band of an NR cell the modem gives none for, when two bands hold its channel ([withNrBands]). Verizon n261
 * neighbours read as n257 by channel alone.
 */
class NrBandsTest {
    private val pcell = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, mcc = "311", mnc = "480", pci = 522, arfcn = 647328, band = 77)

    private fun named(neighbours: List<RadioCell>, frame: NrFrame? = null, serving: RadioCell = pcell): List<Int?> {
        val sim = SimRadio(1, 0, "Verizon", NetworkMode.NR_SA, listOf(serving) + neighbours)
        val resolved = ResolvedSim(sim, null, ResolvedCell(serving, null), emptyList(), neighbours.map { ResolvedCell(it, null) })
        val after = resolved.withNrBands(frame)
        // The SIM's cells and the resolved ones agree.
        assertEquals(after.sim.neighbours.map { it.band }, after.neighbours.map { it.cell.band })
        return after.neighbours.map { it.cell.band }
    }

    private fun neighbour(arfcn: Int, pci: Int = 955) = RadioCell(rat = Rat.NR, role = CellRole.NEIGHBOUR, pci = pci, arfcn = arfcn)

    /** The SIM's NR carriers after [withPscell]: n77 PCell, three n261 of the secondary group sharing PCI 955. */
    private fun grouped(frame: NrFrame?, scg: Boolean = true, mode: NetworkMode = NetworkMode.NR_SA, serving: RadioCell = pcell): List<com.efira.app.modem.qc.DiagNrCarrier> {
        val nr = listOf("""{"cc":0,"pcell":true,"pci":522,"arfcn":647328,"band":77}""") +
            listOf(2_070_933, 2_074_267, 2_075_934).mapIndexed { index, arfcn -> """{"cc":${index + 1},"pcell":false,"pci":955,"arfcn":$arfcn,"band":261,"scg":$scg}""" }
        val diag = com.efira.app.modem.qc.DiagStats.parse(org.json.JSONObject("""{"ok":true,"ms":1000,"carriers":[],"nr":[${nr.joinToString(",")}]}"""))
        val sim = SimRadio(1, 0, "Verizon", mode, listOf(serving), diag = diag)
        return ResolvedSim(sim, null, ResolvedCell(serving, null), emptyList(), emptyList()).withPscell(frame).sim.diag!!.nr
    }

    /** Which of those [withPscell] marks as the PSCell. */
    private fun pscell(frame: NrFrame?, scg: Boolean = true): List<Boolean> = grouped(frame, scg).map { it.pscell }

    @Test
    fun thePscellIsTheCarrierTheSecondaryGroupsSyncNamed() {
        // The group's carriers share a PCI: the SSB channel picks the PSCell.
        assertEquals(listOf(false, false, true, false), pscell(NrFrame(secondary = NrFrame(pci = 955, ssbArfcn = 2_074_267, nrdc = true))))
        // No SSB channel: the group's first carrier with that PCI.
        assertEquals(listOf(false, true, false, false), pscell(NrFrame(secondary = NrFrame(pci = 955, nrdc = true))))
        // No RRC (anonymized log), another PCI, or no secondary group: none.
        assertEquals(listOf(false, false, false, false), pscell(null))
        assertEquals(listOf(false, false, false, false), pscell(NrFrame(secondary = NrFrame(pci = 896, ssbArfcn = 2_074_267, nrdc = true))))
        // An EN-DC leg left over from before a handover to NR is no secondary NR group.
        assertEquals(listOf(false, false, false, false), pscell(NrFrame(secondary = NrFrame(pci = 955, ssbArfcn = 2_074_267))))
    }

    /**
     * Where the modem names no secondary group (Shannon) or only its SpCell (MediaTek), RRC's SCG does: the carriers
     * that are its PSCell and SCells, by PCI and SSB channel.
     */
    @Test
    fun theSecondaryGroupsCarriersAsRrcConfiguredThem() {
        val scg = NrFrame(
            pci = 955, ssbArfcn = 2_074_267, nrdc = true,
            scells = mapOf(1 to NrDuplexing(261, emptyList(), pci = 955, ssbArfcn = 2_070_933)),
        )
        val told = grouped(NrFrame(secondary = scg), scg = false)
        assertEquals(listOf(false, true, true, false), told.map { it.scg })
        assertEquals(listOf(false, false, true, false), told.map { it.pscell })
        // Cells RRC gave no SSB channel: every carrier with their PCI but the PCell.
        val unnamed = grouped(NrFrame(secondary = scg.copy(ssbArfcn = null, scells = mapOf(1 to NrDuplexing(261, emptyList(), pci = 955)))), scg = false)
        assertEquals(listOf(false, true, true, true), unnamed.map { it.scg })
        // Not beside an LTE anchor, nor from an EN-DC leg.
        val anchor = RadioCell(rat = Rat.LTE, role = CellRole.PRIMARY, pci = 101, arfcn = 5230, band = 13)
        assertEquals(listOf(false, false, false, false), grouped(NrFrame(secondary = scg), scg = false, mode = NetworkMode.NR_NSA, serving = anchor).map { it.scg })
        assertEquals(listOf(false, false, false, false), grouped(NrFrame(secondary = scg.copy(nrdc = false)), scg = false).map { it.scg })
    }

    /**
     * Shannon names NR-DC's group from its configurations but not the PSCell's PCI (-1): RRC's sync fills it, in
     * the carriers and the serving cells alike, so the table can mark the PSCell.
     */
    @Test
    fun thePscellsPciFromRrcWhereTheModemGivesNone() {
        val nr = listOf(
            """{"cc":0,"pcell":true,"pci":103,"arfcn":640608,"band":78}""",
            """{"cc":1,"pcell":false,"pci":-1,"arfcn":2071671,"dl_arfcn":2071671,"band":257,"bw":100,"scg":true}""",
            """{"cc":2,"pcell":false,"pci":848,"arfcn":2070015,"band":257,"scg":true}""",
        )
        val diag = com.efira.app.modem.qc.DiagStats.parse(org.json.JSONObject("""{"ok":true,"ms":1000,"carriers":[],"nr":[${nr.joinToString(",")}]}"""))
        // The modem marked the PSCell itself; only its PCI is missing.
        val marked = diag.copy(nr = diag.nr.mapIndexed { index, carrier -> if (index == 1) carrier.copy(pscell = true) else carrier })
        val serving = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, pci = 103, arfcn = 640608, band = 78)
        val group = listOf(
            RadioCell(rat = Rat.NR, role = CellRole.SECONDARY, pci = null, arfcn = 2_071_671, band = 257),
            RadioCell(rat = Rat.NR, role = CellRole.SECONDARY, pci = 848, arfcn = 2_070_015, band = 257),
        )
        val sim = SimRadio(1, 0, "Test", NetworkMode.NR_SA, listOf(serving) + group, diag = marked)
        val frame = NrFrame(secondary = NrFrame(
            pci = 849, ssbArfcn = 2_071_671, nrdc = true,
            scells = mapOf(9 to NrDuplexing(257, emptyList(), pci = 848, ssbArfcn = 2_070_015)),
        ))
        val after = ResolvedSim(sim, null, ResolvedCell(serving, null), group.map { ResolvedCell(it, null) }, emptyList()).withPscell(frame)
        assertEquals(listOf(103, 849, 848), after.sim.diag!!.nr.map { it.pci })
        assertEquals(listOf(false, true, false), after.sim.diag!!.nr.map { it.pscell })
        assertEquals(listOf(849, 848), after.sim.secondary.map { it.pci })
        assertEquals(listOf(849, 848), after.secondary.map { it.cell.pci })
    }

    @Test
    fun theBandRrcGaveTheFrequency() {
        val frame = NrFrame(ssbCarriers = mapOf(2_074_267L to SsbCarrier(240, 261)))
        // Without an MCC: the band RRC named, unless it does not contain the channel.
        val unnamed = pcell.copy(mcc = null)
        assertEquals(listOf(261), named(listOf(neighbour(2_074_267)), frame, unnamed))
        assertEquals(listOf<Int?>(null), named(listOf(neighbour(2_074_267)), NrFrame(ssbCarriers = mapOf(2_074_267L to SsbCarrier(240, 260))), unnamed))
    }

    @Test
    fun aServingCellsBandOnTheSameChannels() {
        // n77 serving (Verizon C-band): a 3.5 GHz neighbour is n77, not the more common n78, in any country.
        assertEquals(listOf(77), named(listOf(neighbour(640_000, 1)), serving = pcell.copy(mcc = "262")))
    }

    @Test
    fun theCountrysBand() {
        assertEquals(listOf(261), named(listOf(neighbour(2_074_267))))
        assertEquals(listOf(257), named(listOf(neighbour(2_074_267)), serving = pcell.copy(mcc = "440", band = 78, arfcn = 636_000)))
        // n5 inside n26: Verizon's 850 MHz is n5.
        assertEquals(listOf(5), named(listOf(neighbour(176_910, 7))))
        // A channel in a single band gets no band here; the channel alone determines it.
        assertEquals(listOf<Int?>(null), named(listOf(neighbour(720_000, 7))))
    }

    @Test
    fun nothingToNameLeavesTheSimAsItWas() {
        val sim = SimRadio(1, 0, "Verizon", NetworkMode.NR_SA, listOf(pcell))
        val resolved = ResolvedSim(sim, null, ResolvedCell(pcell, null), emptyList(), emptyList())
        assertSame(resolved, resolved.withNrBands(null))
        assertNull(pcell.copy(band = null).band)
    }
    /**
     * Which NR carriers go up after [withNrUplinks]: vodafone.de SA, n78 PCell with n3 and n28 SCells, each with uplink
     * figures (a window holding both SCells' grants as RRC moved the uplink, or held ones).
     */
    private fun up(frame: NrFrame?, n3Sent: Boolean = true): List<Boolean> {
        val sent = """"ul_mbps":0.2,"ul_rbs":20.0,"ul_pwr":24.0"""
        val nr = listOf(
            """{"cc":0,"pcell":true,"pci":625,"arfcn":628800,"band":78,$sent}""",
            """{"cc":1,"pcell":false,"pci":598,"arfcn":372750,"band":3${if (n3Sent) ",$sent" else ""}}""",
            """{"cc":2,"pcell":false,"pci":668,"arfcn":156510,"band":28,$sent}""",
        )
        val diag = com.efira.app.modem.qc.DiagStats.parse(org.json.JSONObject("""{"ok":true,"ms":1000,"carriers":[],"nr":[${nr.joinToString(",")}]}"""))
        val primary = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, mcc = "262", mnc = "02", pci = 625, arfcn = 628800, band = 78)
        val sim = SimRadio(1, 0, "vodafone.de", NetworkMode.NR_SA, listOf(primary), diag = diag)
        return ResolvedSim(sim, null, ResolvedCell(primary, null), emptyList(), emptyList()).withNrUplinks(frame).sim.diag!!.nr.map { it.goesUp }
    }

    @Test
    fun anScellsUplinkIsTheOneRrcGaveIt() {
        val n3 = NrDuplexing(3, emptyList(), pci = 598, ssbArfcn = 372750)
        val n28 = NrDuplexing(28, emptyList(), pci = 668, ssbArfcn = 156510)
        // RRC moved the uplink to n3: n28's grants from earlier in the window don't list it.
        val toN3 = NrFrame(pci = 625, scells = mapOf(1 to n3.copy(uplink = true), 2 to n28.copy(uplink = false)))
        assertEquals(listOf(true, true, false), up(toN3))
        // Configured but nothing sent yet: listed.
        assertEquals(listOf(true, true, false), up(toN3, n3Sent = false))
        // Another SSB channel under the same PCI is another cell: no word from RRC, so sending decides.
        assertEquals(listOf(true, true, true), up(NrFrame(scells = mapOf(1 to n3.copy(ssbArfcn = 368500, uplink = false)))))
        // No RRC (a log started mid-connection): an SCell goes up if it sent.
        assertEquals(listOf(true, true, true), up(null))
        assertEquals(listOf(true, false, true), up(null, n3Sent = false))
    }

    /**
     * Power headroom of the vodafone.de n78 + n3 + n28 carriers after [withNrMaxPower] and [withNrPowerLimit], each
     * sending at [dbm].
     */
    private fun headroom(bands: CapabilityBands?, dbm: Double = 20.0, frame: NrFrame? = null): List<Double?> {
        val sent = """"ul_mbps":0.2,"ul_rbs":20.0,"ul_pwr":$dbm"""
        val nr = listOf(
            """{"cc":0,"pcell":true,"pci":625,"arfcn":628800,"band":78,$sent}""",
            """{"cc":1,"pcell":false,"pci":598,"arfcn":372750,"band":3,$sent}""",
            """{"cc":2,"pcell":false,"pci":668,"arfcn":156510,"band":28,$sent}""",
        )
        val diag = com.efira.app.modem.qc.DiagStats.parse(org.json.JSONObject("""{"ok":true,"ms":1000,"carriers":[],"nr":[${nr.joinToString(",")}]}"""))
        val primary = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, mcc = "262", mnc = "02", pci = 625, arfcn = 628800, band = 78)
        val sim = SimRadio(1, 0, "vodafone.de", NetworkMode.NR_SA, listOf(primary), diag = diag)
        return ResolvedSim(sim, null, ResolvedCell(primary, null), emptyList(), emptyList()).withNrMaxPower(bands).withNrPowerLimit(frame).sim.diag!!.nr.map { it.ulPowerHeadroom }
    }

    @Test
    fun headroomIsCountedFromThePhonesMaximumOnTheBand() {
        // No UE Capability: 26 dBm (class 2) on TDD n78, 23 dBm (class 3) on FDD n3 and n28.
        assertEquals(listOf<Double?>(6.0, 3.0, 3.0), headroom(null))
        // Class 3 on n78, class 2 on n3: as the phone said.
        assertEquals(listOf<Double?>(3.0, 6.0, 3.0), headroom(CapabilityBands(nrMaxPower = mapOf(78 to 23.0, 3 to 26.0))))
        // Bands the capability left out keep their own.
        assertEquals(listOf<Double?>(6.0, 3.0, 3.0), headroom(CapabilityBands(nrMaxPower = mapOf(1 to 26.0))))
        // Above the maximum assumed: 0, not below.
        assertEquals(listOf<Double?>(0.0, 0.0, 0.0), headroom(null, dbm = 26.5))
    }

    @Test
    fun theNetworksLimitCapsThePhonesMaximum() {
        val classes = CapabilityBands(nrMaxPower = mapOf(78 to 26.0, 3 to 23.0, 28 to 23.0))
        // vodafone.de: p-Max 26 on the n78 PCell, 23 on the n28 SCell with the uplink, none on n3.
        val cells = NrFrame(
            pci = 625, pcell = NrDuplexing(78, emptyList(), pMax = 26),
            scells = mapOf(1 to NrDuplexing(3, emptyList(), pci = 598, ssbArfcn = 372_750), 2 to NrDuplexing(28, emptyList(), pci = 668, ssbArfcn = 156_510, pMax = 23)),
        )
        assertEquals(listOf<Double?>(6.0, 3.0, 3.0), headroom(classes, frame = cells))
        // The group's p-NR-FR1 of 23 dBm: no more than that on n78 either.
        assertEquals(listOf<Double?>(3.0, 3.0, 3.0), headroom(classes, frame = cells.copy(groupPMax = 23)))
        // A limit above the phone's own changes nothing.
        assertEquals(listOf<Double?>(6.0, 3.0, 3.0), headroom(classes, frame = cells.copy(pcell = NrDuplexing(78, emptyList(), pMax = 33))))
    }

    /**
     * Carrier and cell widths after [withNrWidths]: O2.de n78 PCell (PCI 408, 60 MHz per the modem) with an n3 SCell
     * (PCI 7, 20 MHz).
     */
    private fun widths(frame: NrFrame?): Pair<List<Int?>, List<Int?>> {
        val nr = listOf(
            """{"cc":0,"pcell":true,"pci":408,"arfcn":636768,"band":78,"bw":60}""",
            """{"cc":1,"pcell":false,"pci":7,"arfcn":367530,"band":3,"bw":20}""",
        )
        val diag = com.efira.app.modem.qc.DiagStats.parse(org.json.JSONObject("""{"ok":true,"ms":1000,"carriers":[],"nr":[${nr.joinToString(",")}]}"""))
        val primary = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, mcc = "262", mnc = "03", pci = 408, arfcn = 636768, band = 78, bandwidthKhz = 60_000)
        val scell = RadioCell(rat = Rat.NR, role = CellRole.SECONDARY, pci = 7, arfcn = 367530, band = 3, bandwidthKhz = 20_000)
        val sim = SimRadio(1, 0, "O2", NetworkMode.NR_SA, listOf(primary, scell), diag = diag)
        val after = ResolvedSim(sim, null, ResolvedCell(primary, null), listOf(ResolvedCell(scell, null)), emptyList()).withNrWidths(frame)
        // The resolved cells and the SIM's agree.
        assertEquals(after.sim.cells.first { it.role == CellRole.PRIMARY }.bandwidthKhz, after.primary?.cell?.bandwidthKhz)
        return after.sim.diag!!.nr.map { it.bandwidthMhz } to after.sim.cells.map { it.bandwidthKhz }
    }

    @Test
    fun theCarriersWidthAsRrcGaveIt() {
        // Shannon's SIB1 has no PCI; matched to the PCell by band: 70 MHz, not the modem's 60 (initial part).
        val sib1 = NrFrame(pcell = NrDuplexing(78, emptyList(), widthMhz = 70))
        assertEquals(listOf<Int?>(70, 20) to listOf<Int?>(70_000, 20_000), widths(sib1))
        // SCells match by PCI and SSB channel; the same PCI on another channel is another cell.
        val scell = NrDuplexing(3, emptyList(), widthMhz = 25, pci = 7, ssbArfcn = 367530)
        assertEquals(listOf<Int?>(70, 25) to listOf<Int?>(70_000, 25_000), widths(sib1.copy(scells = mapOf(1 to scell))))
        assertEquals(listOf<Int?>(70, 20) to listOf<Int?>(70_000, 20_000), widths(sib1.copy(scells = mapOf(1 to scell.copy(ssbArfcn = 368500)))))
        // SIB1 of another band (read while scanning) or of another PCI: the modem's width stays.
        assertEquals(listOf<Int?>(60, 20) to listOf<Int?>(60_000, 20_000), widths(NrFrame(pcell = NrDuplexing(28, emptyList(), widthMhz = 10))))
        assertEquals(listOf<Int?>(60, 20) to listOf<Int?>(60_000, 20_000), widths(sib1.copy(pci = 409)))
        // No RRC, or no width in it: the modem's width.
        assertEquals(listOf<Int?>(60, 20) to listOf<Int?>(60_000, 20_000), widths(null))
        assertEquals(listOf<Int?>(60, 20) to listOf<Int?>(60_000, 20_000), widths(NrFrame(pcell = NrDuplexing(78, emptyList()))))
    }

    /**
     * Carrier and cell widths after [withNrWidths] where the PCell and its SCell share a PCI: Jio n78, PCell 634080
     * (100 MHz) and SCell 632736 (30 MHz), both PCI 302, as the modem gave them. [pcellNamed]: whether the modem named the
     * PCell (B823); without it the carriers' "pcell" is null.
     */
    private fun samePci(frame: NrFrame, pcellNamed: Boolean = true): Pair<List<Int?>, List<Int?>> {
        val nr = listOf(
            """{"cc":0,"pcell":${if (pcellNamed) true else null},"pci":302,"arfcn":634080,"band":78,"bw":100}""",
            """{"cc":1,"pcell":${if (pcellNamed) false else null},"pci":302,"arfcn":632736,"band":78,"bw":30}""",
        )
        val diag = com.efira.app.modem.qc.DiagStats.parse(org.json.JSONObject("""{"ok":true,"ms":1000,"carriers":[],"nr":[${nr.joinToString(",")}]}"""))
        val primary = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, mcc = "405", mnc = "862", pci = 302, arfcn = 634080, band = 78, bandwidthKhz = 100_000)
        val scell = RadioCell(rat = Rat.NR, role = CellRole.SECONDARY, pci = 302, arfcn = 632736, band = 78, bandwidthKhz = 30_000)
        val sim = SimRadio(1, 0, "Jio", NetworkMode.NR_SA, listOf(primary, scell), diag = diag)
        val after = ResolvedSim(sim, null, ResolvedCell(primary, null), listOf(ResolvedCell(scell, null)), emptyList()).withNrWidths(frame)
        assertEquals(after.sim.cells.first { it.role == CellRole.SECONDARY }.bandwidthKhz, after.secondary.single().cell.bandwidthKhz)
        return after.sim.diag!!.nr.map { it.bandwidthMhz } to after.sim.cells.map { it.bandwidthKhz }
    }

    @Test
    fun anScellSharingThePcellsPciKeepsItsOwnWidth() {
        val sib1 = NrFrame(pci = 302, pcell = NrDuplexing(78, emptyList(), widthMhz = 100))
        val scell = NrDuplexing(78, emptyList(), widthMhz = 30, pci = 302, ssbArfcn = 632736)
        val both = listOf<Int?>(100, 30) to listOf<Int?>(100_000, 30_000)
        // The SCell's own width from its sCellConfigCommon, not the PCell's from SIB1.
        assertEquals(both, samePci(sib1.copy(scells = mapOf(1 to scell))))
        // Also where the modem named no PCell: the SSB channel tells the cells apart.
        assertEquals(both, samePci(sib1.copy(scells = mapOf(1 to scell)), pcellNamed = false))
        // An SCell configured without an SSB channel is still not the PCell.
        assertEquals(both, samePci(sib1.copy(scells = mapOf(1 to scell.copy(ssbArfcn = null)))))
        // RRC told only the PCell's width: the SCell keeps the modem's.
        assertEquals(both, samePci(sib1))
        assertEquals(listOf<Int?>(90, 30) to listOf<Int?>(90_000, 30_000), samePci(sib1.copy(pcell = NrDuplexing(78, emptyList(), widthMhz = 90))))
    }
}
