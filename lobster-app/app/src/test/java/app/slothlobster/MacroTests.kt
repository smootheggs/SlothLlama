package app.slothlobster

import app.slothlobster.jobs.Macro
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.43: Treasury yields and CFTC positions, read as numbers by their column names. */
class MacroTests {
    @Test
    fun `Treasury curves, nominal and real`() {
        val nominal = "Date,\"1 Mo\",\"1.5 Month\",\"2 Mo\",\"3 Mo\",\"6 Mo\",\"1 Yr\",\"2 Yr\",\"10 Yr\",\"30 Yr\"\n" +
            "12/24/2026,4.30,4.29,4.28,4.25,4.10,3.98,3.80,4.21,4.55\n" +
            "12/23/2026,4.31,,4.27,4.24,4.11,3.97,3.79,4.20,N/A\n"
        val days = Macro.parseYields(nominal)
        assertEquals(listOf("2026-12-23", "2026-12-24"), days.map { it.date })
        assertEquals(4.21, days[1].rates.getValue("10Y"), 1e-12)
        assertEquals(4.29, days[1].rates.getValue("1.5M"), 1e-12)
        assertNull(days[0].rates["30Y"])
        val real = Macro.parseYields("Date,\"5 YR\",\"7 YR\",\"10 YR\",\"20 YR\",\"30 YR\"\n12/24/2026,1.55,1.70,1.85,2.10,2.20\n")
        assertEquals(1.85, real.single().rates.getValue("10Y"), 1e-12)
        // A rate out of bounds, or a header that isn't a tenor, is left out.
        assertTrue(Macro.parseYields("Date,\"10 Yr\",Note\n12/24/2026,99,hello\n").isEmpty())
    }

    @Test
    fun `CFTC disaggregated and financial rows, by column name`() {
        val head = "\"Market_and_Exchange_Names\",\"As_of_Date_In_Form_YYMMDD\",\"Report_Date_as_YYYY-MM-DD\",\"CFTC_Contract_Market_Code\",\"Open_Interest_All\"," +
            "\"Prod_Merc_Positions_Long_All\",\"Prod_Merc_Positions_Short_All\",\"Swap_Positions_Long_All\",\"Swap__Positions_Short_All\"," +
            "\"M_Money_Positions_Long_All\",\"M_Money_Positions_Short_All\",\"Other_Rept_Positions_Long_All\",\"Other_Rept_Positions_Short_All\""
        val gold = "\"GOLD - COMMODITY EXCHANGE INC.\",261222,2026-12-22,088691,520000,20000,90000,15000,250000,210000,40000,60000,30000"
        val corn = "\"CORN - CHICAGO BOARD OF TRADE\",261222,2026-12-22,002602,1500000,1,2,3,4,5,6,7,8"
        val weeks = Macro.parsePositions("$head\n$gold\n$corn\n", Macro.Report.DISAGG)
        val w = weeks.single()
        assertEquals("088691", w.code)
        assertEquals("2026-12-22", w.date)
        assertEquals(210000, w.groups.getValue("Managed money").long)
        assertEquals(250000, w.groups.getValue("Swap dealers").short)
        val tff = "Market_and_Exchange_Names,Report_Date_as_MM_DD_YYYY,CFTC_Contract_Market_Code,Open_Interest_All,Dealer_Positions_Long_All,Dealer_Positions_Short_All," +
            "Asset_Mgr_Positions_Long_All,Asset_Mgr_Positions_Short_All,Lev_Money_Positions_Long_All,Lev_Money_Positions_Short_All\n" +
            "\"JAPANESE YEN - CHICAGO MERCANTILE EXCHANGE\",12/22/2026,097741,250000,10000,90000,60000,20000,30000,80000\n"
        val yen = Macro.parsePositions(tff, Macro.Report.TFF).single()
        assertEquals(80000, yen.groups.getValue("Leveraged funds").short)
        assertEquals(3, yen.groups.size)
    }

    @Test
    fun `fields and dates`() {
        assertEquals(listOf("a", "b, c", "d \"e\""), Macro.fields("a,\"b, c\",\"d \"\"e\"\"\""))
        assertEquals("2026-12-24", Macro.isoDate("12/24/2026"))
        assertEquals("2026-12-22", Macro.isoDate("261222"))
        assertNull(Macro.isoDate("02/30/2026"))
        assertEquals("10Y", Macro.tenor("10 YR"))
        assertNull(Macro.tenor("Note"))
    }

    @Test
    fun `an order says which parts and from when, at most four years back`() {
        val today = java.time.LocalDate.of(2026, 12, 26)
        val a = Macro.request("Markets for SlothDesk: yields positions from 2018-01-01", today)!!
        assertTrue(a.yields && a.positions && a.backfill)
        assertEquals("2023-01-01", a.since.toString())
        val daily = Macro.request("Markets for SlothDesk: yields positions every day at 07:10", today)!!
        assertEquals("2026-01-01", daily.since.toString())
        assertTrue(!daily.backfill)
        assertNull(Macro.request("Markets for SlothDesk", today))
        // CFTC publishes on Fridays: a daily order fetches positions from Saturday to Monday only.
        assertTrue(Macro.positionsDue(daily, java.time.LocalDate.of(2026, 12, 26)))
        assertTrue(!Macro.positionsDue(daily, java.time.LocalDate.of(2026, 12, 23)))
        assertTrue(Macro.positionsDue(a, java.time.LocalDate.of(2026, 12, 23)))
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { z ->
            entries.forEach { (name, text) -> z.putNextEntry(java.util.zip.ZipEntry(name)); z.write(text.toByteArray()); z.closeEntry() }
        }
        return out.toByteArray()
    }

    @Test
    fun `a CFTC zip is read from its one text table, never from a folder entry`() {
        val head = "\"Market_and_Exchange_Names\",\"Report_Date_as_YYYY-MM-DD\",\"CFTC_Contract_Market_Code\",\"Open_Interest_All\"," +
            "\"M_Money_Positions_Long_All\",\"M_Money_Positions_Short_All\"\n"
        val row = "\"GOLD - COMMODITY EXCHANGE INC.\",2026-12-22,\"088691\",520000,210000,20000\n"
        val other = "\"WHEAT\",2026-12-22,\"001602\",400000,1,2\n"
        val weeks = Macro.positionsFromZip(zip("f_year.txt" to head + row + other), Macro.Report.DISAGG)
        assertEquals(1, weeks.size)
        assertEquals(190000L, weeks[0].groups.getValue("Managed money").let { it.long - it.short })
        // A name with a folder in it is passed over; with nothing else, the file is refused.
        val refused = runCatching { Macro.positionsFromZip(zip("../evil.txt" to head + row), Macro.Report.DISAGG) }
        assertTrue(refused.isFailure)
        assertTrue(runCatching { Macro.positionsFromZip(zip("x/f_year.txt" to head + row), Macro.Report.DISAGG) }.isFailure)
    }

    @Test
    fun `overnight rates come from FRED, as numbers in bounds, and only when asked`() {
        val csv = "observation_date,SOFR\n2026-12-22,3.62\n2026-12-23,.\n2026-12-24,3.60\n2026-12-28,99\nnot,a,row\n2025-01-02,4.31\n"
        val r = Macro.parseFred(csv, "SOFR", java.time.LocalDate.of(2026, 1, 1))
        assertEquals(listOf("2026-12-22", "2026-12-24"), r.dates)
        assertEquals(listOf(3.62, 3.60), r.values)
        val today = java.time.LocalDate.of(2026, 12, 26)
        assertTrue(Macro.request("Markets for SlothDesk: yields positions rates", today)!!.rates)
        assertTrue(!Macro.request("Markets for SlothDesk: yields positions", today)!!.rates)
        assertTrue(Macro.request("Markets for SlothDesk: rates", today)!!.let { it.rates && !it.yields && !it.positions })
        assertTrue(Macro.fredUrl("ECBESTRVOLWGTTRMDMNRT", today).endsWith("id=ECBESTRVOLWGTTRMDMNRT&cosd=2026-12-26"))
    }

    @Test
    fun `an overlong line is passed over, and a row bigger than its open interest is dropped`() {
        val lines = Macro.boundedLines(java.io.StringReader("a,b\r\n" + "x".repeat(40) + "\nc,d\nlast"), max = 10).toList()
        assertEquals(listOf("a,b", "c,d", "last"), lines)
        val head = "\"Market_and_Exchange_Names\",\"Report_Date_as_YYYY-MM-DD\",\"CFTC_Contract_Market_Code\",\"Open_Interest_All\"," +
            "\"M_Money_Positions_Long_All\",\"M_Money_Positions_Short_All\"\n"
        val good = "\"GOLD\",2026-12-15,\"088691\",520000,210000,20000\n"
        val shifted = "\"GOLD\",2026-12-22,\"088691\",52000,210000,20000\n"
        val huge = "\"GOLD\",2026-12-29,\"088691\",520000,210000,20000," + "9".repeat(Macro.MAX_LINE_CHARS) + "\n"
        val weeks = Macro.positionsFromZip(zip("f_year.txt" to head + good + shifted + huge), Macro.Report.DISAGG)
        assertEquals(listOf("2026-12-15"), weeks.map { it.date })
    }
}
