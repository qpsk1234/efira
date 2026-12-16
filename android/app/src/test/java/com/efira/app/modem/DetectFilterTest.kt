package com.efira.app.modem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectFilterTest {
    private val rule = DetectRule(
        id = 1, name = "mmWave", slot = 0, plmn = "440-10", rat = Rat.NR, band = 257,
        arfcnMin = 2_070_000, arfcnMax = 2_075_000, cooldownMin = 10,
    )

    private fun snapshot(at: Long, cells: List<RadioCell>) =
        RadioSnapshot(SourceKind.SHANNON, at, listOf(SimRadio(1, 0, "docomo", NetworkMode.NR_SA, cells)))

    private fun pcell() = RadioCell(
        rat = Rat.NR, role = CellRole.PRIMARY, mcc = "440", mnc = "10",
        pci = 100, arfcn = 636_000, band = 78, rsrp = -90.0,
    )

    private fun scell(pci: Int = 848) = RadioCell(
        rat = Rat.NR, role = CellRole.SECONDARY, pci = pci, arfcn = 2_070_015, band = 257, rsrp = -76.0,
    )

    @Test
    fun firesOnceWhilePresentAndRespectsCooldown() {
        val detector = Detector { listOf(rule) }
        assertEquals(1, detector.onReading(snapshot(0, listOf(pcell(), scell()))).size)
        // Still present: suppressed.
        assertTrue(detector.onReading(snapshot(60_000, listOf(pcell(), scell()))).isEmpty())
        // Gone, back inside the cooldown: suppressed.
        assertTrue(detector.onReading(snapshot(120_000, listOf(pcell()))).isEmpty())
        assertTrue(detector.onReading(snapshot(180_000, listOf(pcell(), scell()))).isEmpty())
        // Gone again, back after the cooldown: fires.
        assertTrue(detector.onReading(snapshot(240_000, listOf(pcell()))).isEmpty())
        val fired = detector.onReading(snapshot(700_000, listOf(pcell(), scell())))
        assertEquals(1, fired.size)
        assertEquals(DetectKind.SCELL, fired[0].kind)
        assertTrue(fired[0].detail.contains("n257"))
        assertTrue(fired[0].detail.contains("PCI 848"))
    }

    @Test
    fun pciAndKindAndSlotGate() {
        val pciRule = rule.copy(pci = 849, kinds = setOf(DetectKind.SCELL))
        val detector = Detector { listOf(pciRule) }
        assertTrue(detector.onReading(snapshot(0, listOf(pcell(), scell(848)))).isEmpty())
        assertEquals(1, detector.onReading(snapshot(60_000, listOf(pcell(), scell(849)))).size)
        val slotRule = rule.copy(slot = 1)
        assertTrue(Detector { listOf(slotRule) }.onReading(snapshot(0, listOf(pcell(), scell()))).isEmpty())
    }

    @Test
    fun namedCarriersFromSibAndMeasObject() {
        val detector = Detector { listOf(rule) }
        assertEquals(1, detector.onNamed(0, 0, Rat.NR, 257, listOf(257), 2_071_671, "SIB24").size)
        // Same carrier again inside the cooldown: suppressed.
        assertTrue(detector.onNamed(60_000, 0, Rat.NR, 257, listOf(257), 2_071_671, "SIB24").isEmpty())
        // Measurement object is a different kind: fires.
        assertEquals(1, detector.onNamed(120_000, 0, Rat.NR, 257, listOf(257), 2_071_671, "Obj 3").size)
        // Outside the ARFCN range: no.
        assertTrue(detector.onNamed(180_000, 0, Rat.NR, 257, listOf(257), 2_080_000, "SIB24").isEmpty())
    }

    @Test
    fun unknownBandNeighbourMatchesByChannelOnly() {
        // A neighbour with no stated band: the channel decides, not "any band rule".
        val neighbour = RadioCell(rat = Rat.NR, role = CellRole.NEIGHBOUR, pci = 10, arfcn = 636_000, rsrp = -100.0)
        val n1 = DetectRule(id = 2, name = "n1", rat = Rat.NR, band = 1)
        assertTrue(Detector { listOf(n1) }.onReading(snapshot(0, listOf(pcell(), neighbour))).isEmpty())
        val n78 = DetectRule(id = 3, name = "n78", rat = Rat.NR, band = 78, kinds = setOf(DetectKind.NEIGHBOUR))
        assertEquals(1, Detector { listOf(n78) }.onReading(snapshot(0, listOf(pcell(), neighbour))).size)
        // A PLMN rule does not fire on a reading whose PLMN is unknown.
        val plmnRule = DetectRule(id = 4, name = "x", plmn = "440-10", rat = Rat.NR, band = 78)
        val noPlmn = RadioCell(rat = Rat.NR, role = CellRole.PRIMARY, pci = 100, arfcn = 636_000, band = 78)
        assertTrue(Detector { listOf(plmnRule) }.onReading(snapshot(0, listOf(noPlmn))).isEmpty())
    }

    @Test
    fun jsonRoundTrip() {
        val rules = listOf(rule.copy(kinds = setOf(DetectKind.PCELL, DetectKind.SIB5)))
        assertEquals(rules, DetectRule.read(DetectRule.write(rules)))
    }
}
