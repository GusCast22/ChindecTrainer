package com.chindec.trainer.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class CsvExporterTest {

    @Test fun escaping() {
        assertEquals("plain", CsvExporter.escape("plain"))
        assertEquals("", CsvExporter.escape(null))
        assertEquals("\"a,b\"", CsvExporter.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExporter.escape("say \"hi\""))
        assertEquals("\"line1\nline2\"", CsvExporter.escape("line1\nline2"))
        assertEquals("\" padded \"", CsvExporter.escape(" padded "))
        assertEquals("Extensión", CsvExporter.escape("Extensión"))
    }

    @Test fun formulaInjectionNeutralized() {
        assertEquals("'=SUM(A1)", CsvExporter.escape("=SUM(A1)"))
        assertEquals("'+1", CsvExporter.escape("+1"))
        assertEquals("'@cmd", CsvExporter.escape("@cmd"))
        assertEquals("\"'=1,2\"", CsvExporter.escape("=1,2"))
    }

    @Test fun numbersUseDotDecimalsAndBlankForNull() {
        assertEquals("12.35", CsvExporter.num(12.346))
        assertEquals("70.0", CsvExporter.num(70.0, 1))
        assertEquals("", CsvExporter.num(null))
        assertEquals("", CsvExporter.num(Double.NaN))
    }

    @Test fun fullRowLayout() {
        val row = ExportRow(
            timestampMs = 1_767_225_600_000L, // 2026-01-01T00:00:00Z
            profile = "Me", sessionType = "TEST", routine = null, grip = "Half Crimp", hand = "L",
            setType = "TEST", setIndex = 1, bodyWeightKg = 70.0, peakKg = 45.5, avgKg = 41.25,
            peakPctBw = 65.0, avgPctBw = 58.93, targetKg = null, asymmetryPct = 12.0,
            rampSec = 1.5, holdSec = 5.0, freshness = "FRESH", pain = "GREEN", notes = "felt good, \"strong\"",
        )
        val csv = CsvExporter.toCsv(listOf(row), ZoneOffset.UTC)
        val lines = csv.split("\r\n")
        assertEquals(CsvExporter.HEADER.joinToString(","), lines[0])
        assertEquals(
            "2026-01-01T00:00:00Z,Me,TEST,,Half Crimp,L,TEST,1,70.0,45.50,41.25,65.0,58.9,,12.0,1.5,5.0,FRESH,GREEN,\"felt good, \"\"strong\"\"\"",
            lines[1],
        )
        assertTrue(csv.endsWith("\r\n"))
        assertEquals(20, CsvExporter.HEADER.size)
    }
}
