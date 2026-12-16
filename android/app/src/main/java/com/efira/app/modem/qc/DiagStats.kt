package com.efira.app.modem.qc

import org.json.JSONArray
import org.json.JSONObject

/*
 * Per-carrier physical layer figures over the last reading. Qualcomm's come from the DIAG helper
 * (modemd/efira-diagd.c), which sums the modem's logs into one JSON line per reading; saved logs store the same line,
 * so its keys must not change. Shannon and MediaTek fill the same classes from their own messages. A null figure is
 * one the modem did not report in the window.
 */

/** One LTE carrier over a reading's window. */
data class DiagCarrier(
    /** The carrier's layer 1 index: 0 the PCell, then the SCells. */
    val slot: Int,
    /** The carrier's cell, once the modem has listed its CA (Qualcomm B184); null before. */
    val earfcn: Long?, val pci: Int?, val band: Int?, val bandwidthMhz: Double?,
    /** SCell configured but inactive 1, active 2; the PCell is always 2. */
    val state: Int?,
    /** Serving cell levels, window mean (Qualcomm B193). */
    val rsrp: Double?, val rsrq: Double?, val sinr: Double?,
    val transportBlocks: Int,
    /** DL rate, Mbit/s, of every block scheduled, failed blocks and retransmissions included. */
    val mbps: Double,
    /** UL rate, Mbit/s, of every block sent (retransmissions included); null if the carrier sent nothing. */
    val ulMbps: Double?,
    val bler: Double?, val mcs: Double?, val rbs: Double?,
    /** The modulation most blocks used: "64QAM". */
    val modulation: String?,
    val rank: Int?, val transmissionMode: Int?, val txAntennas: Int?, val rxAntennas: Int?,
    /** Mean layers per block over the window; null if nothing was scheduled. */
    val layers: Double? = null,
    /** Levels per antenna (null where an antenna has none). */
    val rsrpRx: List<Double?>? = null, val rsrqRx: List<Double?>? = null, val sinrRx: List<Double?>? = null,
    /**
     * UL over the window: mean RBs and MCS per grant (excluding the indices reserved for retransmissions), the most
     * used modulation, mean PUSCH and PUCCH transmit power (dBm), and the share of PUSCH blocks that were
     * retransmissions (%). Null if the carrier sent nothing.
     */
    val ulRbs: Double? = null, val ulMcs: Double? = null, val ulModulation: String? = null, val ulPower: Double? = null,
    val ulPucch: Double? = null, val ulBler: Double? = null,
    /** Transport blocks per modulation over the window: QPSK, 16QAM, 64QAM, 256QAM, 1024QAM (UL: BPSK first). */
    val mods: List<Long>? = null, val ulMods: List<Long>? = null,
    /** B126 records per rank 1…4 over the window. Shannon: only the rank last reported (its modem counts none). */
    val ranks: List<Long>? = null,
    /**
     * The phone's channel reports (B14D periodic, B14E aperiodic): window mean wideband CQI per codeword (the second
     * only at rank 2+), the last PMI and the last rank.
     */
    val cqi0: Double? = null, val cqi1: Double? = null, val pmi: Int? = null, val reportedRank: Int? = null,
    /** DL cyclic prefix (normal, extended) found by cell searches (B115), counted since the helper started. */
    val prefixes: List<Long>? = null,
    /**
     * Whether the modem set up the extended UL cyclic prefix for the carrier (Shannon 0x06; Qualcomm B164 of the PCell
     * from connection setup on, the helper's "ul_ecp"). Null where the modem doesn't say (MediaTek; Qualcomm before a
     * connection on the cell, or a B164 version the helper can't read); the cell's SIB2 or a handover command decides
     * then.
     */
    val ulExtendedPrefix: Boolean? = null,
    /**
     * [mbps] per codeword 0 and 1. Qualcomm: each TB's bytes by its own TB index (B173), so the two add up to [mbps];
     * Shannon: the carrier rate split by the codewords' TB sizes (the modem counts per carrier only). Null if the
     * carrier had nothing scheduled.
     */
    val cwMbps: List<Double>? = null,
    /**
     * Mean MCS of codewords 0 and 1, retransmission indices excluded as for [mcs]; null for a codeword without a new
     * block (the second at rank 1). Null if nothing was scheduled.
     */
    val cwMcs: List<Double?>? = null,
    /**
     * Modulation of codewords 0 and 1: the most used in the window (Qualcomm B173, by each TB's own index), the last
     * block's (Shannon 0x12) or L1's last (MediaTek); null for a codeword without a block (the second at rank 1). Null
     * where the modem doesn't tell them apart ([modulation] then covers both).
     */
    val cwModulation: List<String?>? = null,
    /**
     * Whether the network gave the carrier an uplink (UL CA on an SCell), per Shannon's CA item (the SCell's RRC
     * ul-Configuration-r10); null where the modem doesn't say (Qualcomm only reports what was sent).
     */
    val ulConfigured: Boolean? = null,
    /** The UL channel as the modem names it; null where it doesn't (the paired channel is used then). */
    val ulEarfcn: Long? = null,
    /**
     * Path loss the UL power is based on, dB, and the cell's reference signal power it is derived from, dBm (Shannon
     * LTE 0x13: the PCell's).
     */
    val pathloss: Double? = null,
    val rsPower: Double? = null,
    /** The cell's frame timing on RX 0 and 1, in Ts (1/30.72 MHz within the frame) (Qualcomm B193). */
    val frameTiming: List<Long>? = null,
    /** PUSCH frequency hopping: 0 off, else on (Qualcomm B139). */
    val ulHopping: Int? = null,
    /** Antennas the PUSCH was sent on (Qualcomm B16D v48). */
    val ulAntennas: Int? = null,
) {
    val hasUplink: Boolean get() = listOf(ulMbps, ulRbs, ulMcs, ulPower, ulPucch).any { it != null }

    /** The carrier has an uplink: the network says so, or (where the modem doesn't say) it sent in this window. */
    val goesUp: Boolean get() = slot == 0 || ulConfigured ?: hasUplink
}

/** One NR carrier over a reading's window. */
data class DiagNrCarrier(
    /** The modem's carrier index. */
    val cc: Int,
    /** Whether it is the PCell; null until the modem says which one is. */
    val pcell: Boolean?,
    val pci: Int,
    /** NR-ARFCN of the cell's SSB, by which the modem's measurements name the cell. */
    val arfcn: Long,
    /** The carrier as RRC configured it (Qualcomm B825); null before the modem logged that. */
    val dlArfcn: Long?, val band: Int?, val bandwidthMhz: Int?, val scsKhz: Int?, val maxLayers: Int?,
    /** SSB levels; SINR is the best antenna's. */
    val rsrp: Double?, val rsrq: Double?, val sinr: Double?,
    /** The phone's last channel report: wideband CQI and rank. */
    val cqi: Int?, val ri: Int?,
    val transportBlocks: Int,
    /** DL rate, Mbit/s, of every block scheduled, failed blocks and retransmissions included. */
    val mbps: Double,
    /** UL rate, Mbit/s, of every block sent (retransmissions included); null if the carrier sent nothing. */
    val ulMbps: Double?,
    val bler: Double?, val mcs: Double?, val rbs: Double?,
    /** Mean layers per block over the window. */
    val layers: Double?,
    val modulation: String?, val rxAntennas: Int?,
    /** SNR of the carrier's strongest SSB beam from the cell search (X65); not the serving SINR. */
    val beamSinr: Double? = null,
    /** SINR of the tracking reference signal (a CSI-RS), the best antenna's. */
    val csiSinr: Double? = null,
    /**
     * CSI-RS ports the network has the phone measure on. No helper counts them; the app derives them from decoded RRC
     * (CsiPortsTracker). Older logs may carry a Qualcomm helper's count.
     */
    val csiPorts: Int? = null,
    /**
     * The active DL bandwidth part: 0 initial, 1–4 added by RRC. MediaTek reports it (its configuration's active
     * part); otherwise the app derives it from decoded RRC (CsiPortsTracker), only where the network configured a
     * single part.
     */
    val bwp: Int? = null,
    /**
     * The dedicated bandwidth parts RRC configured for the cell. No modem reports them; the app takes them from decoded
     * RRC (CsiPortsTracker). Not written to the readings' JSON.
     */
    val bwps: List<com.efira.app.modem.NrBwp>? = null,
    /** Levels per antenna (null where an antenna has none): RSRP, SS-SINR, CSI-SINR. */
    val rsrpRx: List<Double?>? = null, val sinrRx: List<Double?>? = null, val csiSinrRx: List<Double?>? = null,
    /**
     * UL over the window: mean RBs, MCS (excluding retransmission indices) and layers per grant, the most used
     * modulation, the last transmit mode (SISO, SMSL, SMDL), the share of bytes sent as retransmissions (%), and mean
     * PUSCH and PUCCH transmit power (dBm), each capped at the phone's maximum. Null if the carrier sent nothing.
     */
    val ulRbs: Double? = null, val ulMcs: Double? = null, val ulModulation: String? = null,
    val ulLayers: Double? = null, val ulTxMode: String? = null, val ulPower: Double? = null,
    val ulPucch: Double? = null, val ulBler: Double? = null,
    val mods: List<Long>? = null, val ulMods: List<Long>? = null,
    /** UL NR-ARFCN where the modem names it (Shannon in SA; Qualcomm's RRC configuration, B825). */
    val ulArfcn: Long? = null,
    /**
     * SRS transmit power, dBm, window mean (Shannon: debug statistics; Qualcomm: B884, else B8D2, the last value held
     * a few seconds like its PUCCH).
     */
    val ulSrs: Double? = null,
    /**
     * DL assignments and UL grants per second: Shannon the PCell's DCIs; Qualcomm the carrier's PDSCH and PUSCH
     * records (B887, B883).
     */
    val dlGrants: Double? = null, val ulGrants: Double? = null,
    /** SSB index of the serving beam (Qualcomm B97F). */
    val ssb: Int? = null,
    /**
     * CSI-RSRP, dBm. MediaTek: measured, the mean over receive antennas on the tracking signal. Qualcomm and Shannon
     * report none, so it is derived: Qualcomm the newest SSB RSRP minus 3 dB (the serving beam's where the modem writes
     * B975, else the cell's; its SS-RSRP is a mean, so the two are not exactly 3 dB apart); Shannon the mean of the
     * serving cell's per-antenna RSRP. Every carrier, SCells included, gets its own by the same rule.
     */
    val csiRsrp: Double? = null,
    /**
     * UL MAC and PHY rates, Mbit/s: MAC new data only, PHY every block sent including retransmissions. Qualcomm:
     * [ulMbps] is PHY, MAC is that minus the retransmitted bytes ([ulBler] is their share); Shannon: MAC is metric 13
     * (= [ulMbps]), PHY the helper's sum of PUSCH blocks (v22+; the cell group's, on the PCell).
     */
    val ulMacMbps: Double? = null, val ulPhyMbps: Double? = null,
    /**
     * DL PHY and MAC rates per carrier, Mbit/s: PHY every block scheduled, failures and retransmissions included; MAC
     * the blocks received (Qualcomm: those passing CRC, PHY minus its BLER share; Shannon: metric 16, SCells' from the
     * MAC's own counts, PHY the cell group's on the PCell).
     */
    val dlPhyMbps: Double? = null, val dlMacMbps: Double? = null,
    /** The phone's own power headroom report to the network, dB (MediaTek's "NL1 TxPower Headroom Event"). */
    val ulHeadroom: Double? = null,
    /** The phone's maximum output power on this carrier's band from its UE Capability (NrBands.withNrMaxPower), dBm. */
    val ulMaxPower: Double? = null,
    /** The network's limit on this carrier's transmit power from RRC, p-Max or p-NR-FR1 (NrBands.withNrPowerLimit), dBm. */
    val ulPowerLimit: Double? = null,
    /**
     * In NR-DC's secondary cell group (Qualcomm B825's second list): a carrier beside the master group's on NR alone,
     * as when Verizon adds n261 to n77 (efira-70).
     */
    val scg: Boolean = false,
    /**
     * NR-DC PSCell: the SCG carrier named by RRC's sync ([com.efira.app.modem.withPscell]), or by Shannon's PSCell
     * configuration (metric 55), which gives no PCI (then -1 until RRC fills it). Not written to logs; derived from
     * the log's modem items and RRC again.
     */
    val pscell: Boolean = false,
    /**
     * [ulTpPrb] and [dlTpPrb] from the last window with data, for a carrier idle now ([com.efira.app.modem.withHeld]).
     * Not written to logs; derived from the readings again.
     */
    val heldUlTpPrb: Double? = null,
    val heldDlTpPrb: Double? = null,
    /**
     * An SCell's uplink as RRC configured it ([com.efira.app.modem.withNrUplinks]); null where the log has no RRC for
     * it. Not written to logs; derived from the log's RRC again.
     */
    val ulConfigured: Boolean? = null,
) {
    val hasUplink: Boolean get() = listOf(ulMbps, ulRbs, ulPower, ulPucch, ulSrs).any { it != null }

    /**
     * The carrier has an uplink: always for a cell group's special cell (its PUCCH and random access are there, sent
     * or not); for an SCell if RRC gave it one, else (no RRC) if it sent. Not by sending alone: a window can hold the
     * grants of an SCell whose uplink RRC has just moved to another, and held figures keep it listed afterwards.
     */
    val goesUp: Boolean get() = pcell == true || pscell || (ulConfigured ?: hasUplink)

    /**
     * UL NR-ARFCN: the modem's where given, else derived from the DL one: the same on a TDD band, the band's default
     * spacing below on a paired one (TS 38.101-1 table 5.4.4-1).
     */
    val uplinkArfcn: Long? get() = ulArfcn ?: dlArfcn?.let { down -> band?.let { nrUplinkArfcn(it, down) } }

    /**
     * Power headroom: the phone's own report where the modem gives it, else the gap between PUSCH transmit power and its
     * maximum on this carrier, at least 0 (what it sends never exceeds the maximum). The maximum is the phone's own,
     * capped by the network's limit ([ulPowerLimit]; TS 38.101-1 6.2.4: P-EMAX and the power class bound PCMAX). The
     * phone's own is the one its UE Capability gives ([ulMaxPower]), else by band: 26 dBm (power class 2) on TDD bands
     * and unknown ones, 23 dBm (class 3, the default) on the others, where class 2 came only with Rel-18.
     */
    val ulPowerHeadroom: Double? get() = ulHeadroom ?: ulPower?.let { sent ->
        val most = (ulMaxPower ?: bandMaxPower()).let { own -> ulPowerLimit?.let { minOf(own, it) } ?: own }
        (most - sent).coerceAtLeast(0.0)
    }

    private fun bandMaxPower(): Double {
        val band = band ?: nrBandForArfcn(arfcn) ?: return CLASS_2_DBM
        return if (band >= 257 || nrDuplex(band) == "TDD") CLASS_2_DBM else CLASS_3_DBM
    }

    /**
     * Bits per resource block in a UL grant: PHY rate ÷ grants per second ÷ mean RBs; the last window's
     * ([heldUlTpPrb]) while the carrier sends nothing.
     */
    val ulTpPrb: Double? get() = tpPrb(ulPhyMbps, ulGrants, ulRbs) ?: heldUlTpPrb

    /** The same for DL: PHY rate ÷ assignments per second ÷ mean RBs; the last window's while idle. */
    val dlTpPrb: Double? get() = tpPrb(dlPhyMbps, dlGrants, rbs) ?: heldDlTpPrb

    private fun tpPrb(phyMbps: Double?, grants: Double?, rbs: Double?): Double? {
        val phy = phyMbps ?: return null
        val count = grants?.takeIf { it > 0 } ?: return null
        val blocks = rbs?.takeIf { it > 0 } ?: return null
        return phy * 1e6 / count / blocks
    }

    private companion object {
        /** Maximum output power of power classes 2 and 3, dBm (TS 38.101-1 table 6.2.1-1). */
        const val CLASS_2_DBM = 26.0
        const val CLASS_3_DBM = 23.0
    }
}

/**
 * Mean RBs per grant (DL: per assignment) over all NR carriers in one direction, each carrier weighted by its grants
 * per second. Without grants, the plain mean of the carriers' RBs.
 */
fun nrGrantRbs(carriers: List<DiagNrCarrier>, uplink: Boolean): Double? {
    val withRbs = carriers.mapNotNull { c -> (if (uplink) c.ulRbs else c.rbs)?.let { it to (if (uplink) c.ulGrants else c.dlGrants) } }
    if (withRbs.isEmpty()) return null
    val weighed = withRbs.filter { (_, grants) -> grants != null && grants > 0 }
    if (weighed.isEmpty()) return withRbs.sumOf { it.first } / withRbs.size
    return weighed.sumOf { (rbs, grants) -> rbs * grants!! } / weighed.sumOf { it.second!! }
}

/** An LTE cell measured besides the serving ones (B193's other records), by its best RX chain. */
data class DiagLteNeighbour(val earfcn: Long, val pci: Int, val rsrp: Double, val rsrq: Double?, val sinr: Double?)

/**
 * A measured beam of a non-serving NR cell: [beam] is its SSB index (null if the modem names none, MediaTek's 255);
 * [sinr] where the modem gives it (MediaTek).
 */
data class DiagNrNeighbour(val arfcn: Long, val pci: Int, val beam: Int?, val rsrp: Double, val rsrq: Double, val sinr: Double? = null)

/**
 * NR throughput per layer over the modem's last second, Mbit/s DL and UL: MAC, RLC and PDCP. PDCP is the split
 * bearer's, so it includes LTE's share.
 */
data class NrLayerRates(
    val macDown: Double, val macUp: Double,
    val rlcDown: Double?, val rlcUp: Double?,
    val pdcpDown: Double?, val pdcpUp: Double?,
    /** DL PHY rate: transport blocks received over the scheduler's last second; null if none were scheduled. */
    val phyDown: Double? = null,
)

/**
 * A GPRS TBF as the modem set it up (Qualcomm 0x522A / 0x5228): TFI (null where the modem names none: Shannon),
 * timeslots as logged (bit 0 = TS 7 … bit 7 = TS 0), EGPRS window.
 */
data class GprsTbf(val tfi: Int?, val timeslots: Int, val egprs: Boolean, val window: Int?) {
    /** Timeslot numbers, lowest first. */
    val timeslotList: List<Int> get() = (0..7).filter { timeslots shr (7 - it) and 1 == 1 }
}

/**
 * GPRS / EDGE over the modem's last second (Qualcomm 0x5231, 0x5234, the TBFs; the helper's sums): timeslots, levels,
 * user data rate per direction (after SNDCP decompression), RLC data blocks per second, shares of RLC blocks and LLC
 * PDUs retransmitted and of LLC PDUs received in error (%), UL coding scheme (1–4 CS-1–4, 7–15 MCS-1–9).
 */
data class DiagGprs(
    val dlTimeslots: Int, val ulTimeslots: Int, val rxDbm: Int, val txDbm: Int?, val timingAdvance: Int?,
    val dlKbps: Double?, val ulKbps: Double?, val dlBlocks: Double?, val ulBlocks: Double?,
    val rlcRetx: Double?, val llcRetx: Double?, val llcBler: Double?,
    val ulCodingScheme: Int?, val dlTbf: GprsTbf?, val ulTbf: GprsTbf?,
    /**
     * DL: the most common coding scheme of the blocks addressed to the UE, and the RLC rate of blocks received intact
     * (0x524D–0x5253).
     */
    val dlCodingScheme: Int? = null, val dlRlcKbps: Double? = null,
    /** UL RLC data rate where the modem counts octets itself (Shannon); else derived from [ulBlocks]. */
    val ulRlcKbps: Double? = null,
)

/**
 * A GSM dedicated channel as the modem holds it (Qualcomm 0x5135 / 0x5076 / 0x5139 / 0x513A): type (0 TCH/F, 1 TCH/H,
 * 2 SDCCH/4, 3 SDCCH/8), subchannel, timeslot, TSC, hopping with MAIO and HSN, ARFCN (the first of [frequencies]),
 * ciphering (0 = A5/1; null off), channel mode (TS 44.018 §10.5.2.6), DTX; TX power control level and timing advance;
 * radio link timeout counter; SACCH report RxLev (0–63) and RxQual (0–7), full and sub. Null where the modem has not
 * reported lately.
 */
data class GsmDedicatedChannel(
    val type: Int?, val subchannel: Int?, val timeslot: Int?, val tsc: Int?, val hopping: Boolean?, val maio: Int?, val hsn: Int?,
    val arfcn: Int?, val frequencies: Int?, val cipher: Int?, val mode: Int?, val dtx: Boolean?,
    val txLevel: Int?, val timingAdvance: Int?, val radioLinkCounter: Int?,
    val rxLevFull: Int?, val rxLevSub: Int?, val rxQualFull: Int?, val rxQualSub: Int?,
)

/** A cell's reselection values as the modem computed them (0x51FC): ARFCN, RxLev average (0–63), C1, C2. */
data class GsmReselection(val arfcn: Int, val rxLev: Int, val c1: Int, val c2: Int)

/** A timeslot the phone receives on: ARFCN, RX power (dBm) and C/I (dB). */
data class GsmTimeslotChannel(val arfcn: Int, val timeslot: Int, val rxDbm: Double, val ci: Double?)

/**
 * The speech frames of a call (0x5079): the traffic channel (7 TCH FS, 10 HS, 11 AFS, 12 AHS, 27 WFS), the commonest
 * DL codec mode (0–7 AMR 4.75–12.2; 8 + i AMR-WB mode i), UL codec mode indication (an index into [acsUl]), the active
 * codec sets (bit i = mode i) and the commonest quality in this order: speech good, degraded, onset, bad, SID first,
 * SID update, SID bad, no data.
 */
data class GsmSpeech(val channel: Int, val dlMode: Int?, val ulIndex: Int?, val acsDl: Int?, val acsUl: Int?, val quality: Int?)

/**
 * 3G as the modem measures it (Shannon's HSPA items, SdmDecode.umtsStats): UE transmit power (dBm), measured SIR (dB),
 * transport channel BLER (%), the DL TPC command share (%); the last random access: most preambles, power offset (dB),
 * power sent (dBm), and the cell's PRACH power limit (dBm).
 */
data class DiagWcdma(
    val txPower: Double? = null,
    val sir: Double? = null,
    val bler: Double? = null,
    val tpcDown: Double? = null,
    val rachMaxPreambles: Int? = null,
    val rachPowerOffset: Int? = null,
    val rachTxPower: Double? = null,
    val rachMaxTxPower: Int? = null,
    /** RRC state as the modem names it: CELL_DCH, CELL_FACH, CELL_PCH, URA_PCH, IDLE (MediaTek EM messages). */
    val rrcState: String? = null,
)

/**
 * GSM from the modem's L1 and RR logs (Qualcomm): in a call, C/I (mean burst SNR, dB), the dedicated channel and its
 * speech; C1/C2 of the serving cell (first) and neighbours; the timeslots received on with their C/I.
 */
data class DiagGsm(
    val ci: Double?, val dedicated: GsmDedicatedChannel?,
    val reselection: List<GsmReselection> = emptyList(),
    val channels: List<GsmTimeslotChannel> = emptyList(),
    val speech: GsmSpeech? = null,
    /** UE transmit power (dBm) and timing advance in a call or GPRS transfer, where the modem gives them (MediaTek). */
    val txDbm: Int? = null,
    val timingAdvance: Int? = null,
)

/**
 * The DIAG helper's logs by subscription ([DiagStats.subscriptions]): [counts] for none, 1, 2 and other; [logs] which
 * codes came under which.
 */
data class DiagSubscriptions(val counts: List<Long>, val logs: List<Logs>) {
    data class Logs(val subscription: Int, val code: String, val count: Long)
}

/** One reading's window: every carrier's figures and the modem's other reports. */
data class DiagStats(val windowMs: Long, val carriers: List<DiagCarrier>, val nr: List<DiagNrCarrier> = emptyList(),
    /** LTE and NR timing advance from the last random access, as the network sent it; reset on serving cell change. */
    val lteTimingAdvance: Int? = null, val nrTimingAdvance: Int? = null,
    /** NR beams measured besides the serving ones, strongest first; null if none were measured lately. */
    val nrNeighbours: List<DiagNrNeighbour>? = null,
    /** LTE neighbours measured in the last seconds, with the SINR no other report has. */
    val lteNeighbours: List<DiagLteNeighbour> = emptyList(),
    /**
     * NR throughput per layer as the modem counts it (Shannon's metrics; Qualcomm: the helper's sums of transport
     * blocks and RLC/PDCP counters, B84D/B842); null where it doesn't.
     */
    val nrLayers: NrLayerRates? = null,
    /**
     * LTE's, likewise (Qualcomm: B087, B097, B0A4; Shannon: RLC 0x4B and PDCP 0x4C, MAC from the carriers' rates). With
     * NR the split bearer's PDCP counts as NR's, so LTE PDCP is then only signalling (Qualcomm) or nothing (Shannon).
     */
    val lteLayers: NrLayerRates? = null,
    /**
     * A call's RTP over the last second, received and sent (Shannon: LTE 0x71 / 0x70, summed by the helper); null
     * outside calls.
     */
    val rtpDown: com.efira.app.modem.RtpStream? = null,
    val rtpUp: com.efira.app.modem.RtpStream? = null,
    /** The call's speech codecs, where the modem names them (MediaTek). */
    val speech: com.efira.app.modem.SpeechCodecs? = null,
    /** The call's RTCP round trip and header compression rate (Qualcomm, efira-71); null while unreported. */
    val callLink: com.efira.app.modem.CallLink? = null,
    /** Current NR RRC state as text (IDLE, CONNECTING, CONNECTED), where the modem reports it (Shannon in SA). */
    val nrRrcState: String? = null,
    /**
     * The last NR preamble's power, dBm, from UL power control (Qualcomm 0xB884: the lower of the requested power and
     * the phone's maximum), held until the next; used where the random access attempt doesn't give its own.
     */
    val nrPrachPower: Double? = null,
    /** Modem details beyond the standard statistics. */
    val debug: ModemDebug? = null,
    /** GPRS / EDGE while the SIM is on GSM (Qualcomm). */
    val gprs: DiagGprs? = null,
    /** GSM C/I and dedicated channel (Qualcomm). */
    val gsm: DiagGsm? = null,
    /** 3G figures from the modem's own items (Shannon) that its RRC signalling doesn't carry. */
    val wcdma: DiagWcdma? = null,
    /**
     * Each NR carrier has its own throughput (Qualcomm: the helper sums each carrier's transport blocks); false where
     * the modem counts the cell group as one, reported on the PCell (Shannon).
     */
    val nrRatesByCarrier: Boolean = false,
    /**
     * NR DL scheduler figures (grants, RBs, MCS, PHY, rank) are per carrier although UL rates are per group: Shannon
     * from helper v26, which counts slot records per carrier. Qualcomm has them via [nrRatesByCarrier].
     */
    val nrDownByCarrier: Boolean = nrRatesByCarrier,
    /**
     * NR UL scheduler figures (grants, RBs, MCS, modulations, retransmissions, PHY, power per channel) are per carrier:
     * Shannon from helper v31, which counts UL slot records per carrier, each UL CA carrier separately. Older helpers
     * put the cell group's figures on the PCell.
     */
    val nrUpByCarrier: Boolean = nrRatesByCarrier,
    /**
     * The modem's LTE scheduler was read for the window, so an LTE carrier with nothing on it really had nothing: its
     * BLER and RBs are 0 for DL ([lteDownCounted]) and UL ([lteUpCounted]), and DL modulations too
     * ([lteDownModsCounted]: QPSK … 1024QAM), from a session's first quiet second, even before the carrier ever had a
     * figure (Shannon: 0x12 or the helper's sum of it, 0x13, the helper's modulations). False where the source doesn't
     * say; such a figure is 0 only once the modem has reported it ([com.efira.app.modem.LinkHold]).
     */
    val lteDownCounted: Boolean = false,
    val lteDownModsCounted: Boolean = false,
    val lteUpCounted: Boolean = false,
    /** UL modulations are counted too (Shannon: helper's sum of 0x13, v35): QPSK … 256QAM are 0 where none was sent. */
    val lteUpModsCounted: Boolean = false,
    /**
     * How the DIAG helper's logs arrived since it started (efira-70): by the subscription in their header (none, first,
     * second, other), and which came under a non-SIM subscription or, for NR, under the second. Shows where NR-DC SCG
     * logs go: on an SM8850 (one SIM) under 17 (0x10 + SIM 1), which the helper (efira-72 on) reads as SIM 1's SCG
     * (still counted as "other" here). Null where the helper doesn't count.
     */
    val subscriptions: DiagSubscriptions? = null) {
    /**
     * NR cell group DL PHY rate, Mbit/s: every carrier's transport blocks (the PHY rate in the layer figures where the
     * modem counts it that way).
     */
    val nrPhyDown: Double?
        get() = nrLayers?.phyDown ?: if (nrRatesByCarrier) nr.filter { it.transportBlocks > 0 }.takeIf { it.isNotEmpty() }?.sumOf { it.mbps }
        else (nr.firstOrNull { it.pcell == true } ?: nr.firstOrNull())?.takeIf { it.transportBlocks > 0 }?.mbps

    /**
     * The same for UL: every carrier's blocks sent, retransmissions included; per carrier where the modem counts them
     * (Qualcomm's rate, Shannon's PHY per carrier from helper v31), else the group's figure on the PCell (Shannon
     * v22–v30).
     */
    val nrPhyUp: Double?
        get() = (if (nrRatesByCarrier) nr.mapNotNull { it.ulMbps } else nr.mapNotNull { it.ulPhyMbps }).takeIf { it.isNotEmpty() }?.sum()

    /** DL of all carriers together, LTE and NR, Mbit/s. */
    val totalMbps: Double get() = (carriers.map { it.mbps } + nr.map { it.mbps }).sum()

    /** UL of all carriers together, Mbit/s. */
    val totalUlMbps: Double get() = (carriers.mapNotNull { it.ulMbps } + nr.mapNotNull { it.ulMbps }).sum()

    /**
     * CA as the modem lists it: the PCell and the configured SCells, in the modem's order. Empty until the modem has
     * listed them; a list without the PCell counts as none.
     */
    val caCarriers: List<DiagCarrier>
        get() {
            val listed = carriers.filter { it.earfcn != null && it.pci != null }.filter { it.slot == 0 || (it.state ?: 0) > 0 }
            return if (listed.none { it.slot == 0 }) emptyList() else listed.sortedBy { it.slot }
        }

    /**
     * UL CA: an activated SCell also transmits. False without one; null where the modem doesn't say which SCells have
     * an uplink (Qualcomm) and none sent this window.
     */
    val ulCa: Boolean?
        get() {
            val scells = caCarriers.ifEmpty { carriers }.filter { it.slot != 0 }
            if (scells.any { it.state == 2 && it.goesUp }) return true
            return if (scells.all { it.ulConfigured != null }) false else null
        }

    /**
     * The PCell's figures for the cell on this channel and PCI. Once the modem has named its PCell, only that cell gets
     * them, not another SIM's cell or a stale one.
     */
    fun forPcell(earfcn: Long, pci: Int): DiagCarrier? =
        carriers.firstOrNull { it.slot == 0 && (it.earfcn == null || it.earfcn == earfcn && it.pci == pci) }

    /** An SCell's figures, matched by channel and PCI (the modem's SCell numbering differs from QMI's). */
    fun forScell(earfcn: Long, pci: Int): DiagCarrier? = carriers.firstOrNull { it.slot > 0 && it.earfcn == earfcn && it.pci == pci }

    companion object {
        /** A reading from its JSON line: the DIAG helper's "stats" answer, or what [toJson] wrote into a log. */
        fun parse(o: JSONObject): DiagStats {
            val line = Line(o)
            val nr = o.optJSONArray("nr").objects().map { nrCarrier(Line(it), line) }
            // The NR DL PHY rate is the sum of every carrier's scheduled blocks; a log's line has it written out.
            val nrLayers = if (line.exact) line.layers("nr") else line.layers("nr")?.takeIf { nr.isNotEmpty() }?.copy(phyDown = nr.sumOf { it.mbps })
            return DiagStats(
                windowMs = o.optLong("ms"),
                carriers = o.getJSONArray("carriers").objects().map { lteCarrier(Line(it)) },
                nr = nr,
                lteTimingAdvance = line.whole("lte_ta"), nrTimingAdvance = line.whole("nr_ta"),
                nrNeighbours = o.optJSONArray("nr_nb")?.rows()?.map { DiagNrNeighbour(it.getLong(0), it.getInt(1), it.numberAt(2)?.toInt(), it.getDouble(3), it.getDouble(4), it.numberAt(5)) },
                lteNeighbours = o.optJSONArray("lte_nb")?.rows().orEmpty().map { DiagLteNeighbour(it.getLong(0), it.getInt(1), it.getDouble(2), it.numberAt(3), it.numberAt(4)) },
                nrLayers = nrLayers, lteLayers = line.layers("lte"),
                rtpDown = o.optJSONArray("rtp_down")?.let(::rtp), rtpUp = o.optJSONArray("rtp_up")?.let(::rtp),
                speech = o.optJSONArray("speech")?.let { com.efira.app.modem.SpeechCodecs(if (it.isNull(0)) null else it.optString(0), if (it.isNull(1)) null else it.optString(1)) },
                callLink = callLink(line.whole("rtt"), o.optJSONArray("rohc"), line.whole("rtp_rat")),
                nrRrcState = line.text("nr_rrc"), nrPrachPower = line.number("nr_prach"),
                debug = line.json.optJSONObject("dbg")?.let(ModemDebug::parse),
                gprs = o.optJSONObject("gprs")?.let(::gprs),
                gsm = o.optJSONObject("gsm")?.let(::gsm),
                wcdma = o.optJSONObject("wcdma")?.let(::wcdma),
                // The helper's line always has per-carrier NR rates; a log's line says how its modem counted them.
                nrRatesByCarrier = !line.exact || o.optBoolean("nr_by_cc"), nrDownByCarrier = !line.exact || o.optBoolean("nr_down_by_cc"),
                nrUpByCarrier = !line.exact || o.optBoolean("nr_up_by_cc"),
                subscriptions = o.optJSONArray("subs")?.let { counts ->
                    DiagSubscriptions(
                        (0 until counts.length()).map { counts.optLong(it) },
                        o.optJSONArray("sub_logs")?.rows().orEmpty().map { DiagSubscriptions.Logs(it.getInt(0), it.getString(1), it.getLong(2)) },
                    )
                },
            )
        }

        /** A JSON object of the line, read by key; a missing key reads as null. */
        private class Line(val json: JSONObject) {
            /** Written by [toJson] into a log: every figure is explicit, none derived from another. */
            val exact: Boolean = json.optInt("exact") == 1
            private val windowMs: Long? = json.optLong("ms").takeIf { it > 0 }

            fun number(key: String): Double? = if (json.has(key)) json.getDouble(key) else null
            fun whole(key: String): Int? = if (json.has(key)) json.getInt(key) else null
            fun long(key: String): Long? = if (json.has(key)) json.getLong(key) else null
            fun flag(key: String): Boolean? = if (json.has(key)) json.getBoolean(key) else null
            fun text(key: String): String? = json.optString(key).ifEmpty { null }

            /** Counts by kind (blocks by modulation, records by rank…). */
            fun counts(key: String): List<Long>? = json.optJSONArray(key)?.let { list -> List(list.length()) { list.optLong(it) } }

            /** A level per antenna, null where an antenna has none. */
            fun levels(key: String): List<Double?>? = json.optJSONArray(key)?.let { list -> List(list.length()) { list.numberAt(it) } }

            /** A pair for the two codewords; null for a list of another length. */
            fun <T> pair(key: String, item: (JSONArray, Int) -> T): List<T>? = json.optJSONArray(key)?.takeIf { it.length() == 2 }?.let { list -> List(2) { item(list, it) } }

            /**
             * DL rate of every scheduled block: "mbps_sched" where the helper separates it from the blocks received
             * ("mbps"); older lines have only the latter.
             */
            fun scheduled(): Double = json.optDouble("mbps_sched", json.optDouble("mbps", 0.0))

            /** A window count as a per-second rate, by the whole reading's window ([of]); null if absent. */
            fun aSecond(key: String, of: Line): Double? {
                val window = of.windowMs ?: return null
                return json.optLong(key).takeIf { it > 0 }?.let { it * 1000.0 / window }
            }

            /** A technology's rates per layer: MAC, RLC, PDCP, each DL and UL; null where the modem counted none. */
            fun layers(key: String): NrLayerRates? {
                val rates = json.optJSONObject("layers")?.optJSONArray(key)?.takeIf { it.length() == 6 } ?: return null
                if ((0 until 6).all { rates.isNull(it) }) return null
                val phy = if (exact) json.optJSONObject("phy_down")?.let { if (it.has(key)) it.getDouble(key) else null } else null
                return NrLayerRates(rates.numberAt(0) ?: 0.0, rates.numberAt(1) ?: 0.0, rates.numberAt(2), rates.numberAt(3), rates.numberAt(4), rates.numberAt(5), phy)
            }
        }

        private fun lteCarrier(c: Line) = DiagCarrier(
            slot = c.json.getInt("slot"),
            earfcn = c.long("earfcn"), pci = c.whole("pci"), band = c.whole("band"), bandwidthMhz = c.number("bw"), state = c.whole("state"),
            rsrp = c.number("rsrp"), rsrq = c.number("rsrq"), sinr = c.number("sinr"),
            transportBlocks = c.json.optInt("tb"), mbps = c.scheduled(), ulMbps = c.number("ul_mbps"),
            bler = c.number("bler"), mcs = c.number("mcs"), rbs = c.number("rbs"), modulation = c.text("mod"),
            rank = c.whole("rank"), transmissionMode = c.whole("tm"), txAntennas = c.whole("tx"), rxAntennas = c.whole("rx"),
            layers = c.number("layers"),
            rsrpRx = c.levels("rsrp_rx"), rsrqRx = c.levels("rsrq_rx"), sinrRx = c.levels("sinr_rx"),
            ulRbs = c.number("ul_rbs"), ulMcs = c.number("ul_mcs"), ulModulation = c.text("ul_mod"),
            ulPower = c.number("ul_pwr"), ulPucch = c.number("ul_pucch"), ulBler = c.number("ul_bler"),
            mods = c.counts("mods"), ulMods = c.counts("ul_mods"), ranks = c.counts("ranks"),
            cqi0 = c.number("cqi0"), cqi1 = c.number("cqi1"), pmi = c.whole("pmi"), reportedRank = c.whole("ri"), prefixes = c.counts("cp"),
            ulExtendedPrefix = c.flag("ul_ecp"),
            cwMbps = c.pair("mbps_cw") { list, at -> list.optDouble(at, 0.0) },
            cwMcs = c.pair("mcs_cw") { list, at -> list.numberAt(at) },
            cwModulation = c.pair("mod_cw") { list, at -> if (list.isNull(at)) null else list.optString(at).ifEmpty { null } },
            ulConfigured = c.flag("ul_conf"), ulEarfcn = c.long("ul_earfcn"),
            pathloss = c.number("pathloss"), rsPower = c.number("rs_pwr"),
            frameTiming = c.counts("ft")?.takeIf { it.size == 2 },
            ulHopping = c.whole("ul_hop"), ulAntennas = c.whole("ul_ant"),
        )

        /** Assumed offset of Qualcomm's CSI-RS below the SSB, dB. */
        private const val CSI_BELOW_SSB_DB = 3.0

        /**
         * A carrier's [DiagNrCarrier.csiRsrp]: from the line, else (Qualcomm helper efira-41+) derived from the
         * carrier's own SSB.
         */
        private fun Line.csiRsrp(): Double? =
            number("csi_rsrp") ?: (number("beam_rsrp") ?: number("rsrp_last"))?.let { it - CSI_BELOW_SSB_DB }

        /** An NR carrier from [line]; its counts become per-second rates by the reading's window. */
        private fun nrCarrier(c: Line, line: Line): DiagNrCarrier {
            val exact = line.exact
            val up = c.number("ul_mbps")
            return DiagNrCarrier(
                cc = c.json.getInt("cc"), pcell = if (c.json.isNull("pcell")) null else c.json.getBoolean("pcell"),
                pci = c.json.getInt("pci"), arfcn = c.json.getLong("arfcn"),
                dlArfcn = c.long("dl_arfcn"), band = c.whole("band"), bandwidthMhz = c.whole("bw"), scsKhz = c.whole("scs"), maxLayers = c.whole("max_layers"),
                rsrp = c.number("rsrp"), rsrq = c.number("rsrq"), sinr = c.number("sinr"), cqi = c.whole("cqi"), ri = c.whole("ri"),
                transportBlocks = c.json.optInt("tb"), mbps = c.scheduled(), ulMbps = up,
                bler = c.number("bler"), mcs = c.number("mcs"), rbs = c.number("rbs"), layers = c.number("layers"),
                modulation = c.text("mod"), rxAntennas = c.whole("rx"),
                beamSinr = c.number("bsinr"), csiSinr = c.number("csinr"), csiPorts = c.whole("csi_ports"), bwp = c.whole("bwp"),
                rsrpRx = c.levels("rsrp_rx"), sinrRx = c.levels("sinr_rx"), csiSinrRx = c.levels("csinr_rx"),
                ulRbs = c.number("ul_rbs"), ulMcs = c.number("ul_mcs"), ulModulation = c.text("ul_mod"),
                ulLayers = c.number("ul_layers"), ulTxMode = c.text("ul_tx_mode"), ulPower = c.number("ul_pwr"),
                ulPucch = c.number("ul_pucch"), ulBler = c.number("ul_bler"),
                mods = c.counts("mods"), ulMods = c.counts("ul_mods"),
                ulArfcn = c.long("ul_arfcn"), ulSrs = c.number("ul_srs"),
                // Grants per second: the carrier's DL assignments and UL grants to the phone's own RNTIs in the window,
                // retransmissions included, one DCI each (a helper's line may already have them per second).
                dlGrants = c.number("dl_gr") ?: if (exact) null else c.aSecond("tb", line),
                ulGrants = c.number("ul_gr") ?: if (exact) null else c.aSecond("ul_tb", line),
                ssb = c.whole("ssb"), csiRsrp = c.csiRsrp(),
                // "ul_bler" is the retransmitted share of bytes sent; MAC is the rest, as in the helper's own UL MAC.
                ulMacMbps = if (exact) c.number("ul_mac") else up?.let { it * (1 - (c.number("ul_bler") ?: 0.0) / 100) },
                ulPhyMbps = if (exact) c.number("ul_phy") else up,
                // "mbps" counts blocks that passed CRC; helpers without "mbps_sched" give nothing else.
                dlPhyMbps = if (exact) c.number("dl_phy") else c.scheduled().takeIf { c.json.has("tb") },
                dlMacMbps = if (exact || c.json.has("mbps_sched")) c.number("mbps") else null,
                ulHeadroom = c.number("ul_phr"), scg = c.json.optBoolean("scg"),
            )
        }

        /**
         * "rtt" (ms), "rohc" ([received, sent] %, null for none) and "rtp_rat" (1 LTE, 2 WLAN, 3 NR5G) as the helper
         * and [toJson] write them; null without any.
         */
        private fun callLink(rtt: Int?, rohc: JSONArray?, rat: Int?): com.efira.app.modem.CallLink? {
            fun rate(at: Int) = rohc?.takeIf { it.length() > at && !it.isNull(at) }?.getDouble(at)
            return com.efira.app.modem.CallLink(rtt?.takeIf { it > 0 }, rate(0), rate(1), com.efira.app.modem.CallLink.accessOf(rat))
                .takeIf { it.roundTripMs != null || it.rohcDown != null || it.rohcUp != null || it.access != null }
        }

        /** A call's RTP as [toJson] writes it (without SSRC), or a MediaTek one as MtkCall writes it (with SSRC). */
        private fun rtp(a: JSONArray): com.efira.app.modem.RtpStream? = if (a.length() < 12) null else com.efira.app.modem.RtpStream(
            a.getInt(0), a.getInt(1), if (a.isNull(2)) null else a.getInt(2), a.getInt(3), a.optLong(12), a.getInt(4), a.getInt(5), a.getDouble(6), a.getInt(7),
            if (a.isNull(8)) null else a.getLong(8), a.getLong(9), if (a.isNull(10)) null else a.getLong(10), if (a.isNull(11)) null else a.getLong(11),
        )

        private fun wcdma(w: JSONObject): DiagWcdma {
            fun number(k: String) = w.optDouble(k).takeIf { !it.isNaN() }
            fun int(k: String) = if (w.has(k) && !w.isNull(k)) w.optInt(k) else null
            return DiagWcdma(
                txPower = number("tx"), sir = number("sir"), bler = number("bler"), tpcDown = number("tpc_dl"),
                rachMaxPreambles = int("rach_max"), rachPowerOffset = int("rach_offset"), rachTxPower = number("rach_tx"), rachMaxTxPower = int("rach_max_tx"),
                rrcState = w.optString("rrc").takeIf { it.isNotEmpty() },
            )
        }

        private fun gsm(g: JSONObject): DiagGsm {
            val d = g.optJSONObject("ded")
            fun i(k: String) = if (d != null && d.has(k) && !d.isNull(k)) d.getInt(k) else null
            fun pair(k: String, at: Int) = d?.optJSONArray(k)?.takeIf { it.length() == 2 }?.optInt(at)
            val dedicated = d?.let {
                GsmDedicatedChannel(
                    i("type"), i("sub")?.takeIf { it >= 0 }, i("tn"), i("tsc"), i("hop")?.let { it != 0 }, i("maio"), i("hsn"),
                    i("arfcn")?.takeIf { it >= 0 }, i("freqs"), i("cipher")?.takeIf { it >= 0 }, i("mode"), i("dtx")?.let { it != 0 },
                    i("txlev"), i("ta"), i("rlt"), pair("rxlev", 0), pair("rxlev", 1), pair("rxqual", 0), pair("rxqual", 1),
                )
            }
            val reselection = g.optJSONArray("resel")?.let { a ->
                (0 until a.length()).mapNotNull { k -> a.optJSONArray(k)?.takeIf { it.length() == 4 }?.let { GsmReselection(it.getInt(0), it.getInt(1), it.getInt(2), it.getInt(3)) } }
            }.orEmpty()
            val channels = g.optJSONArray("chans")?.let { a ->
                (0 until a.length()).mapNotNull { k ->
                    a.optJSONArray(k)?.takeIf { it.length() == 4 }?.let { GsmTimeslotChannel(it.getInt(0), it.getInt(1), it.getDouble(2), if (it.isNull(3)) null else it.getDouble(3)) }
                }
            }.orEmpty()
            val speech = g.optJSONObject("speech")?.let { s ->
                fun n(k: String) = s.optInt(k, -1).takeIf { it >= 0 }
                val acs = s.optJSONArray("acs")
                GsmSpeech(s.optInt("ch"), n("dl"), n("ul"), acs?.optInt(0, -1)?.takeIf { it > 0 }, acs?.optInt(1, -1)?.takeIf { it > 0 }, n("q"))
            }
            return DiagGsm(
                if (g.has("ci")) g.getDouble("ci") else null, dedicated, reselection, channels, speech,
                if (g.has("tx")) g.getInt("tx") else null, if (g.has("ta")) g.getInt("ta") else null,
            )
        }

        private fun gprs(g: JSONObject): DiagGprs {
            fun d(k: String) = if (g.has(k) && !g.isNull(k)) g.getDouble(k) else null
            fun tbf(k: String) = g.optJSONArray(k)?.takeIf { it.length() == 4 }?.let { a ->
                GprsTbf(a.getInt(0).takeIf { it >= 0 }, a.getInt(1), a.getInt(2) != 0, a.getInt(3).takeIf { it > 0 })
            }
            return DiagGprs(
                g.optInt("dl_ts"), g.optInt("ul_ts"), g.optInt("rx"), g.optInt("tx").takeIf { it > 0 }, if (g.has("ta")) g.optInt("ta") else null,
                d("dl_kbps"), d("ul_kbps"), d("dl_blocks"), d("ul_blocks"), d("rlc_retx"), d("llc_retx"), d("llc_bler"),
                g.optInt("ul_cs").takeIf { it > 0 }, tbf("dl_tbf"), tbf("ul_tbf"),
                g.optInt("dl_cs").takeIf { it > 0 }, d("dl_rlc_kbps"), d("ul_rlc_kbps"),
            )
        }
    }
}

/** A JSON list element as a number; null where the element is null. */
private fun JSONArray.numberAt(index: Int): Double? = if (isNull(index)) null else getDouble(index)

/** A JSON list's objects; empty for no list. */
private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }

/** A JSON list of lists, row by row. */
private fun JSONArray.rows(): List<JSONArray> = List(length()) { getJSONArray(it) }
