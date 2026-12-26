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
}
