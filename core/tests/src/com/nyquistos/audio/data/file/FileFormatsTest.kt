/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.data.file

import com.nyquistos.audio.domain.model.CustomFilter
import com.nyquistos.audio.domain.model.DacConfig
import com.nyquistos.audio.domain.model.Deemphasis
import com.nyquistos.audio.domain.model.FilterShape
import com.nyquistos.audio.domain.model.IirBandwidth
import com.nyquistos.audio.domain.model.OscillatorBias
import com.nyquistos.audio.domain.model.Stage2Symmetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FileFormatsTest {
    private val filter = CustomFilter(
        stage1 = List(128) { (it - 64) * 1000 },
        stage2 = List(14) { -8388608 + it },
        stage2Symmetry = Stage2Symmetry.COSINE,
    )

    private val everything = DacConfig(
        masterTrim = 0x3fffffff, leftLevel = 200, rightLevel = 0,
        filterShape = FilterShape.CUSTOM, customFilter = filter,
        iirBandwidth = IirBandwidth.BYPASS, deemphasis = Deemphasis.KHZ_44_1,
        dpllBandwidth = 0, dpllLockSpeed = 15, muteOnUnlock = false, groundOnUnlock = true,
        thdCompensation = true, thdC2 = -32768, thdC3 = 32767, automuteTime = 255,
        automuteLevelDb = -127, automuteRamp = true, volumeRampRate = 0, softStartTime = 20,
        polarityInvert = true, oscillatorBias = OscillatorBias.QUARTER,
    )

    @Test
    fun presetFilesRoundTrip() {
        val text = PresetFileFormat.write("Mine \"quoted\" \\ \u00e9", everything)
        val read = PresetFileFormat.read(text)
        assertEquals("Mine \"quoted\" \\ \u00e9", read.name)
        assertEquals(everything, read.settings)
    }

    @Test
    fun presetFilesDropAFilterThatIsNotSelected() {
        val read = PresetFileFormat.read(
            PresetFileFormat.write("A", everything.copy(filterShape = FilterShape.SLOW_ROLL_OFF)))
        assertNull(read.settings.customFilter)
    }

    @Test
    fun presetFilesTakeDefaultsAndIgnoreUnknownFields() {
        val read = PresetFileFormat.read(
            """{"format": "nyquist-dac-preset", "version": 2, "name": "Later",
               "settings": {"thdC2": 16, "someNewField": [1, {"x": null}]}, "extra": true}""")
        assertEquals(DacConfig(thdC2 = 16), read.settings)
    }

    @Test
    fun presetFilesRejectWhatIsNotAValidPreset() {
        val bad = listOf(
            "",
            "[]",
            """{"format": "something", "version": 1, "name": "A", "settings": {}}""",
            """{"format": "nyquist-dac-preset", "name": "A", "settings": {}}""",
            """{"format": "nyquist-dac-preset", "version": 0, "name": "A", "settings": {}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "", "settings": {}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A"}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A",
                "settings": {"leftLevel": 300}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A",
                "settings": {"leftLevel": 1.5}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A",
                "settings": {"masterTrim": 4294967296}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A",
                "settings": {"deemphasis": "KHZ_96"}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A",
                "settings": {"filterShape": "CUSTOM"}}""",
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A",
                "settings": {"muteOnUnlock": "yes"}}""",
        )
        for (text in bad) {
            assertThrows(text, PresetFileFormat.FormatException::class.java) { PresetFileFormat.read(text) }
        }
    }

    @Test
    fun coefficientFilesRoundTrip() {
        assertEquals(filter, CoefficientFileFormat.read(CoefficientFileFormat.write(filter)))
    }

    @Test
    fun coefficientFilesTakeCommentsHexAndSeparators() {
        val text = buildString {
            append("# a filter\n\n[stage1]  # first\n")
            append(List(127) { "1" }.joinToString(", ")).append(", 0x7fffff\n")
            append("[STAGE2]\n0xffffff; -0x800000\n").append(List(12) { "0" }.joinToString(" "))
            append("\n")
        }
        val read = CoefficientFileFormat.read(text)
        assertEquals(Stage2Symmetry.SINE, read.stage2Symmetry)
        assertEquals(8388607, read.stage1.last())
        assertEquals(-1, read.stage2[0])
        assertEquals(-8388608, read.stage2[1])
    }

    @Test
    fun coefficientFilesSayWhatIsWrongWhere() {
        val good = CoefficientFileFormat.write(filter).lines()
        fun error(text: String) =
            assertThrows(CoefficientFileFormat.FormatException::class.java) { CoefficientFileFormat.read(text) }
        assertEquals(1, error("1 2 3\n[stage1]").line)
        assertEquals(2, error("[stage1]\n1 2 x\n").line)
        assertEquals(2, error("[stage1]\n8388608\n").line)
        assertEquals(2, error("[stage1]\n0x1000000\n").line)
        assertEquals(1, error("symmetry = odd\n").line)
        assertEquals(1, error("gain = 2\n").line)
        // Counts are checked once the file is read.
        val short = good.filterIndexed { i, _ -> i != 3 }.joinToString("\n")
        val e = error(short)
        assertEquals(0, e.line)
        assertTrue(e.message!!.contains("128"))
        assertEquals(0, error("[stage1]\n").line)
    }
}
