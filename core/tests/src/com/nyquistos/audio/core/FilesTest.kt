/*
 * SPDX-FileCopyrightText: The NyquistOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.nyquistos.audio.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesTest {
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
        val text = PresetFile.write("Mine \"quoted\" \\ \u00e9", everything)
        val read = PresetFile.read(text)
        assertEquals("Mine \"quoted\" \\ \u00e9", read.name)
        assertEquals(everything, read.settings)
    }

    @Test
    fun presetFilesDropAFilterThatIsNotSelected() {
        val read = PresetFile.read(
            PresetFile.write("A", everything.copy(filterShape = FilterShape.SLOW_ROLL_OFF)))
        assertNull(read.settings.customFilter)
    }

    @Test
    fun presetFilesTakeDefaultsAndIgnoreUnknownFields() {
        val read = PresetFile.read(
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
            """{"format": "nyquist-dac-preset", "version": 1, "name": "A", "name": "B",
                "settings": {}}""",
        )
        for (text in bad) {
            assertThrows(text, PresetFile.FormatException::class.java) { PresetFile.read(text) }
        }
    }

    @Test
    fun jsonIsStrict() {
        assertEquals(mapOf("a" to listOf(1L, -2.5, true, null, "x\u00e9\n")),
            Json.parse("""{"a": [1, -2.5, true, null, "x\u00e9\n"]}"""))
        for (text in listOf("{", "[1,]", "{\"a\":1,}", "01", "1.", "\"\t\"", "[1] 2", "nul",
                "\"\\x\"", "[".repeat(100) + "]".repeat(100))) {
            assertThrows(text, Json.ParseException::class.java) { Json.parse(text) }
        }
    }

    @Test
    fun coefficientFilesRoundTrip() {
        assertEquals(filter, CoefficientFile.read(CoefficientFile.write(filter)))
    }

    @Test
    fun coefficientFilesTakeCommentsHexAndSeparators() {
        val text = buildString {
            append("# a filter\n\n[stage1]  # first\n")
            append(List(127) { "1" }.joinToString(", ")).append(", 0x7fffff\n")
            append("[STAGE2]\n0xffffff; -0x800000\n").append(List(12) { "0" }.joinToString(" "))
            append("\n")
        }
        val read = CoefficientFile.read(text)
        assertEquals(Stage2Symmetry.SINE, read.stage2Symmetry)
        assertEquals(8388607, read.stage1.last())
        assertEquals(-1, read.stage2[0])
        assertEquals(-8388608, read.stage2[1])
    }

    @Test
    fun coefficientFilesSayWhatIsWrongWhere() {
        val good = CoefficientFile.write(filter).lines()
        fun error(text: String) =
            assertThrows(CoefficientFile.FormatException::class.java) { CoefficientFile.read(text) }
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
