package app.localmind.assistant

import app.localmind.assistant.domain.econ.DataError
import app.localmind.assistant.domain.econ.Describe
import app.localmind.assistant.domain.econ.Dist
import app.localmind.assistant.domain.econ.EconData
import app.localmind.assistant.domain.econ.Formula
import app.localmind.assistant.domain.econ.Models
import app.localmind.assistant.domain.econ.Ols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10

/**
 * 1.62: the econometrics engine, checked against NIST's certified values for the Longley data
 * (a hard case for least squares) and against SciPy and NumPy for everything NIST doesn't certify.
 */
class EconUnitTests {

    private val longley = """
        y,x1,x2,x3,x4,x5,x6
        60323,83.0,234289,2356,1590,107608,1947
        61122,88.5,259426,2325,1456,108632,1948
        60171,88.2,258054,3682,1616,109773,1949
        61187,89.5,284599,3351,1650,110929,1950
        63221,96.2,328975,2099,3099,112075,1951
        63639,98.1,346999,1932,3594,113270,1952
        64989,99.0,365385,1870,3547,115094,1953
        63761,100.0,363112,3578,3350,116219,1954
        66019,101.2,397469,2904,3048,117388,1955
        67857,104.6,419180,2822,2857,118734,1956
        68169,108.4,442769,2936,2798,120445,1957
        66513,110.8,444546,4681,2637,121950,1958
        68655,112.6,482704,3813,2552,123366,1959
        69564,114.2,502601,3931,2514,125368,1960
        69331,115.7,518173,4806,2572,127852,1961
        70551,116.9,554894,4007,2827,130081,1962
    """.trimIndent()

    /** Log relative error, NIST's measure: the number of digits that agree. */
    private fun lre(got: Double, want: Double) = if (got == want) 15.0 else -log10(abs(got - want) / abs(want))
    private fun near(got: Double, want: Double, rel: Double = 1e-8) = abs(got - want) <= rel * maxOf(1e-300, abs(want))

    private fun fitLongley(errors: Ols.Errors = Ols.Errors.CLASSIC) =
        Ols.fit(Formula.design(EconData.csv(longley), "y ~ x1 + x2 + x3 + x4 + x5 + x6"), errors)

    @Test
    fun `NIST Longley to at least 9 digits`() {
        val f = fitLongley()
        val beta = listOf(-3482258.63459582, 15.0618722713733, -0.358191792925910E-01, -2.02022980381683, -1.03322686717359, -0.511041056535807E-01, 1829.15146461355)
        val se = listOf(890420.383607373, 84.9149257747669, 0.334910077722432E-01, 0.488399681651699, 0.214274163161675, 0.226073200069370, 455.478499142212)
        f.coefficients.forEachIndexed { i, c ->
            assertTrue("β$i: ${c.estimate}", lre(c.estimate, beta[i]) >= 9)
            assertTrue("se$i: ${c.se}", lre(c.se, se[i]) >= 9)
        }
        assertTrue(lre(f.residualSe, 304.854073561965) >= 9)
        assertTrue(lre(f.r2, 0.995479004577296) >= 9)
        assertTrue(lre(f.f!!, 330.285339234588) >= 9)
        assertTrue(near(f.fP!!, 4.984030528724813e-10, 1e-6))
        assertEquals(9, f.dfResid)
    }

    @Test
    fun `robust and Newey-West errors match an independent calculation`() {
        val want = mapOf(
            Ols.Errors.HC0 to listOf(832211.5720891717, 51.22034745793133, 0.02457599737692656, 0.38323910759160745, 0.14624500011855607, 0.15820849604593015, 428.38437118572443),
            Ols.Errors.HC1 to listOf(1109615.4294522288, 68.2937966105751, 0.032767996502568744, 0.5109854767888099, 0.19499333349140807, 0.21094466139457352, 571.1791615809659),
            Ols.Errors.HC2 to listOf(1202369.497660724, 67.49208211103571, 0.03653404985054396, 0.5533367083970313, 0.20522087190651986, 0.2232367173181013, 617.5929474493971),
            Ols.Errors.HC3 to listOf(1799477.2039827334, 91.11938655729499, 0.05562398760017497, 0.8221334901840816, 0.29878925430751885, 0.3249058196231381, 922.807828121888),
            Ols.Errors.HAC to listOf(966959.8392228141, 64.59886632847765, 0.02372633288623243, 0.38738110457782154, 0.16219720324110923, 0.1657487863469504, 500.63625135233934)
        )
        for ((errors, se) in want) {
            val f = fitLongley(errors)
            f.coefficients.forEachIndexed { i, c -> assertTrue("$errors se$i ${c.se} vs ${se[i]}", near(c.se, se[i], 1e-6)) }
        }
        assertEquals(2, Ols.defaultLags(16))
    }

    @Test
    fun `diagnostics match`() {
        val f = fitLongley()
        fun test(name: String) = f.tests.first { it.name == name }
        assertTrue(near(test("Durbin–Watson").statistic, 2.559487689280547, 1e-7))
        assertTrue(near(test("Jarque–Bera").statistic, 0.6841355859470492, 1e-6))
        assertTrue(near(test("Jarque–Bera").p, 0.7103000497244454, 1e-6))
        assertTrue(near(test("Breusch–Pagan").statistic, 2.509663207661763, 1e-6))
        assertTrue(near(test("Breusch–Pagan").p, 0.8673846348549218, 1e-6))
        // Exact (by fractions): 2.27271. NumPy's lstsq gives 0.048 here, which is the point of Longley.
        assertTrue(near(test("RESET").statistic, 2.2727103129087634, 1e-6))
        assertTrue(near(test("RESET").p, 0.17354375114917428, 1e-6))
        val vif = listOf(135.5324382800302, 1788.5134827182983, 33.61889059605124, 3.5889301934450457, 399.1510223125613, 758.9805974072442)
        f.coefficients.drop(1).forEachIndexed { i, c -> assertTrue("vif$i", near(c.vif!!, vif[i], 1e-6)) }
        assertNull(f.coefficients[0].vif)
        assertTrue(near(f.conditionNumber, 43275.04244619227, 1e-5))
        assertTrue(near(f.logLik, -109.6174348084734, 1e-9))
        assertTrue(near(f.aic, 233.2348696169468, 1e-9))
        assertTrue(near(f.bic, 238.64299067262527, 1e-9))
        assertTrue(near(f.cooks.max(), 0.6139168266765548, 1e-6))
        // The notes say what matters: few rows, overlapping regressors, an ill-conditioned design.
        val notes = f.notes.joinToString(" ") { it.text }
        assertTrue(notes, notes.contains("Only 16 rows") && notes.contains("VIF above 10") && notes.contains("Condition number"))
        assertTrue(notes.contains("row 5"))
    }

    @Test
    fun `hypotheses and predictions`() {
        val f = fitLongley()
        val w = Ols.hypothesis(f, "x2 = 0, x3 = 0")
        assertTrue(near(w.statistic, 46.714138449655565, 1e-6))
        assertTrue(near(w.p, 1.7668589942287998e-05, 1e-5))
        assertTrue(near(Ols.hypothesis(f, "b2 = 0, b3 = 0").statistic, 46.714138449655565, 1e-6))
        assertTrue(Ols.hypothesis(f, "x4 = x5").p in 0.0..1.0)
        assertTrue(runCatching { Ols.hypothesis(f, "x2 * x3 = 0") }.exceptionOrNull() is DataError)
        assertTrue(runCatching { Ols.hypothesis(f, "b9 = 0") }.exceptionOrNull() is DataError)
        val mean = DoubleArray(7) { j -> if (j == 0) 1.0 else f.design.x[j].average() }
        val p = Ols.predict(f, mean)
        assertTrue(near(p.value, 65317.000000000095, 1e-9))
        assertTrue(near(p.meanLow, 65144.5930435202, 1e-8))
        assertTrue(near(p.high, 66027.85209234862, 1e-8))
    }

    @Test
    fun `distributions match SciPy`() {
        assertTrue(near(Dist.tCdf(2.1, 9.0), 0.967440858793924, 1e-10))
        assertTrue(near(Dist.tTwoSided(2.1, 9.0), 0.06511828241215196, 1e-10))
        assertTrue(near(Dist.tQuantile(0.975, 9.0), 2.262157162798205, 1e-10))
        assertTrue(near(Dist.tQuantile(0.975, 1000.0), 1.9623390808264083, 1e-10))
        assertTrue(near(Dist.tCdf(-40.0, 3.0), 1.7190340394579253e-05, 1e-8))
        assertTrue(near(Dist.fUpper(2.5, 3.0, 40.0), 0.07325435201794983, 1e-10))
        assertTrue(near(Dist.fQuantile(0.95, 3.0, 40.0), 2.8387453980206403, 1e-9))
        assertTrue(near(Dist.chiUpper(3.84, 1.0), 0.05004352124870519, 1e-10))
        assertTrue(near(Dist.chiUpper(100.0, 50.0), 3.454931382984871e-05, 1e-9))
        assertTrue(near(Dist.chiQuantile(0.95, 10.0), 18.307038053275146, 1e-9))
        assertTrue(near(Dist.chiUpper(1e-3, 4.0), 0.9999998750416589, 1e-12))
        assertTrue(near(Dist.normalCdf(-8.0), 6.22096057427174e-16, 1e-8))
        assertTrue(near(Dist.normalCdf(1.645), 0.9500150944608786, 1e-12))
        assertTrue(near(Dist.normalQuantile(0.99), 2.3263478740408408, 1e-10))
        assertTrue(near(Dist.normalQuantile(1e-10), -6.361340902404056, 1e-9))
    }

    @Test
    fun `CSV is read as data, within caps`() {
        val d = EconData.csv("name,\"Sales, USD\",Growth\nNorth,\"1,234.5\",5%\nSouth,NA,−2.5%\n\"West \"\"A\"\"\",900,\n")
        assertEquals(listOf("name", "Sales_USD", "Growth"), d.columns.map { it.name })
        assertFalse(d.columns[0].isNumber)
        assertEquals(listOf("North", "South", "West \"A\""), d.columns[0].text)
        assertEquals(1234.5, d.columns[1].numbers!![0], 0.0)
        assertTrue(d.columns[1].numbers!![1].isNaN())
        assertEquals(-0.025, d.columns[2].numbers!![1], 1e-15)
        assertTrue(d.columns[2].numbers!![2].isNaN())
        // European: semicolons and decimal commas.
        val eu = EconData.csv("a;b\n1.234,5;2\n3,25;4\n")
        assertEquals(1234.5, eu.columns[0].numbers!![0], 0.0)
        // No header: names are made.
        assertEquals(listOf("x1", "x2"), EconData.csv("1,2\n3,4\n").columns.map { it.name })
        assertEquals(listOf("a", "A_2"), EconData.csv("a,A\n1,2\n").columns.map { it.name })
        assertTrue(runCatching { EconData.csv("a\n" + "1\n".repeat(EconData.MAX_ROWS + 5)) }.exceptionOrNull() is DataError)
        assertTrue(runCatching { EconData.csv((1..70).joinToString(",") { "c$it" }) }.exceptionOrNull() is DataError)
    }

    private val small = EconData.csv(
        "y,x,region,t\n" + listOf(
            "3.1,1,North,1", "4.9,2,South,2", "7.2,3,North,3", "8.8,4,West,4", "11.1,5,South,5",
            "13.2,6,West,6", "14.8,7,North,7", "17.1,8,South,8", ",9,West,9", "21.2,10,North,10"
        ).joinToString("\n")
    )

    @Test
    fun `formulas read as statsmodels reads them`() {
        val d = Formula.design(small, "y ~ x + C(region)")
        assertEquals(listOf("Intercept", "x", "region: South", "region: West"), d.names)
        assertEquals(9, d.n)
        assertEquals(1, d.dropped)
        assertEquals(listOf("x", "x:t"), Formula.design(small, "y ~ x + x:t - 1").names)
        assertEquals(listOf("Intercept", "x", "t", "x:t"), Formula.design(small, "y ~ x*t").names)
        val logged = Formula.design(small, "log(y) ~ I(x^2) + lag(x, 1)")
        assertEquals(listOf("Intercept", "I(x^2)", "x_lag1"), logged.names)
        assertEquals(8, logged.n) // the first row has no lag, one y is missing
        assertTrue(near(logged.y[0], kotlin.math.ln(4.9)))
        assertEquals(7, Formula.design(small, "diff(y) ~ x").n) // no diff for the first row, nor either side of the missing y
        for ((bad, says) in listOf(
            "y ~ region" to "C(region)", "y ~ nope" to "no column called nope", "y x" to "~", "y ~ x - x" to "Only − 1",
            "y ~ C(t) + C(region) + x + t" to ""
        )) {
            val e = runCatching { Ols.fit(Formula.design(small, bad)) }.exceptionOrNull()
            assertTrue("$bad: $e", e is DataError && e.message!!.contains(says))
        }
        // Perfect collinearity is named.
        val twice = EconData.csv("y,a,b\n1,1,2\n2,2,4\n4,3,6\n3,4,8\n5,5,10\n")
        val e = runCatching { Ols.fit(Formula.design(twice, "y ~ a + b")) }.exceptionOrNull()
        assertTrue("${e?.message}", e is DataError && e.message!!.startsWith("b is an exact combination"))
    }

    @Test
    fun `describe and correlate`() {
        val s = Describe.summary(EconData.csv(longley).column("y")!!)!!
        assertEquals(16, s.n)
        assertTrue(near(s.mean, 65317.0, 1e-12))
        val (names, m) = Describe.correlations(EconData.csv(longley))
        assertEquals(7, names.size)
        assertEquals(1.0, m[0][0], 0.0)
        assertTrue(m[0][2] > 0.98)
        val g = Describe.groups(small.column("region")!!)!!
        assertEquals(listOf("North" to 4, "South" to 3, "West" to 3), g.levels)
        assertTrue(Ols.report(fitLongley()).contains("Breusch–Pagan"))
    }

    // --- 1.62: what Stata, EViews and R users expect around the fit ---

    private fun decades(): app.localmind.assistant.domain.econ.Dataset {
        val d = EconData.csv(longley)
        val years = d.column("x6")!!.numbers!!
        val decade = years.map { y -> when { y < 1950 -> "late40s"; y < 1955 -> "early50s"; y < 1960 -> "late50s"; else -> "60s" } }
        return d.copy(columns = d.columns + app.localmind.assistant.domain.econ.Column("decade", null, decade))
    }

    @Test
    fun `clustered errors match Stata's CR1`() {
        val data = decades()
        val design = Formula.design(data, "y ~ x2 + x3 + x4")
        val groups = design.rows.map { data.column("decade")!!.text!![it] }
        val f = Ols.fit(design, Ols.Errors.CLUSTER, groups = groups)
        val se = listOf(389.43127491094924, 0.0025497063639130673, 0.19678850963679037, 0.14833337690809237)
        val p = listOf(8.596867472092332e-07, 0.0005312123453718982, 0.027126892774245674, 0.04732444456090976)
        f.coefficients.forEachIndexed { i, c ->
            assertTrue("se$i ${c.se}", near(c.se, se[i], 1e-7))
            assertTrue("p$i ${c.p}", near(c.p, p[i], 1e-6))
        }
        assertEquals(4, f.clusters)
        assertEquals(3, f.dfTest)
        assertTrue(runCatching { Ols.fit(design, Ols.Errors.CLUSTER) }.exceptionOrNull() is DataError)
    }

    @Test
    fun `rows chosen as Stata's if chooses them`() {
        val data = decades()
        val d = Formula.design(data, "y ~ x2 + x3 + x4", "x6 >= 1950")
        assertEquals(13, d.n)
        val b = listOf(53580.10553581194, 0.04102611787709868, -0.8438151691266449, -0.5582177065918713)
        Ols.fit(d).coefficients.forEachIndexed { i, c -> assertTrue(near(c.estimate, b[i], 1e-8)) }
        assertEquals(8, Formula.design(data, "y ~ x2", "decade == \"late50s\" or decade == '60s'").n)
        assertEquals(3, Formula.design(data, "y ~ x2", "x6 >= 1950 & x6 < 1953").n)
        assertEquals(14, Formula.design(data, "y ~ x2", "decade != \"60s\" | log(x2) > 13.2").n)
        for (bad in listOf("x6", "decade > \"a\"", "x2 == \"text\"", "nope > 1")) {
            assertTrue(bad, runCatching { Formula.design(data, "y ~ x2", bad) }.exceptionOrNull() is DataError)
        }
    }

    @Test
    fun `new columns as generate makes them`() {
        val (d, said) = Formula.generate(EconData.csv(longley), "lny = log(y)")
        assertEquals("Added lny", said)
        assertTrue(near(d.column("lny")!!.numbers!![0], kotlin.math.ln(60323.0)))
        val (d2, said2) = Formula.generate(d, "dy = diff(lny)")
        assertEquals("Added dy (1 missing)", said2)
        val (d3, said3) = Formula.generate(d2, "lny = log10(y)")
        assertEquals("Replaced lny", said3)
        assertEquals(d2.columns.size, d3.columns.size)
        assertTrue(runCatching { Formula.generate(d, "2x = y") }.exceptionOrNull() is DataError)
        assertTrue(runCatching { Formula.generate(d, "z = log(0 * y)") }.exceptionOrNull() is DataError)
    }

    @Test
    fun `models side by side, and the data kept as CSV`() {
        val data = EconData.csv(longley)
        val a = Ols.fit(Formula.design(data, "y ~ x2"))
        val b = Ols.fit(Formula.design(data, "y ~ x2 + x3 + x4"), Ols.Errors.HC3)
        val c = Ols.compare(listOf(a, b))
        assertEquals(listOf("Intercept", "x2", "x3", "x4"), c.terms)
        assertNull(c.cells[0]["x3"])
        val text = Ols.compareReport(c)
        assertTrue(text, text.contains("(2)") && text.contains("***") && text.contains("Robust HC3"))
        val again = EconData.csv(EconData.toCsv(data))
        assertEquals(data.columns.map { it.name }, again.columns.map { it.name })
        assertTrue(data.columns.zip(again.columns).all { (x, y) -> x.numbers!!.contentEquals(y.numbers!!) })
        val sample = EconData.csv(EconData.Samples.LONGLEY)
        assertEquals(16, sample.rows)
        assertEquals("employed", sample.columns[0].name)
    }

    @Test
    fun `SlothDesk prices on the dates they share`() {
        val bundle = app.localmind.assistant.data.desk.PriceBundle(series = mapOf(
            "GLD" to app.localmind.assistant.data.desk.PriceSeries("bars", dates = listOf("2026-01-02", "2026-01-05", "2026-01-06", "2026-01-07"), closes = listOf(100.0, 102.0, 101.0, 103.0)),
            "DTB3" to app.localmind.assistant.data.desk.PriceSeries("rate", dates = listOf("2026-01-05", "2026-01-06", "2026-01-07", "2026-01-08"), values = listOf(0.04, 0.041, 0.039, 0.04))
        ))
        assertEquals(listOf("DTB3", "GLD"), app.localmind.assistant.data.econ.DeskPrices.names(bundle))
        val d = app.localmind.assistant.data.econ.DeskPrices.dataset(bundle, listOf("GLD", "DTB3"))
        assertEquals(3, d.rows)
        val names = d.columns.map { it.name }
        assertEquals(5, names.size)
        assertEquals("date", names[0])
        val ret = d.columns[2].numbers!!
        assertTrue(ret[0].isNaN())
        assertTrue(near(ret[1], kotlin.math.ln(101.0 / 102.0)))
        assertTrue(names[4].endsWith("_chg"))
        assertTrue(near(d.columns[4].numbers!![2], 0.039 - 0.041))
        val few = runCatching { Formula.design(d, "${names[2]} ~ ${names[4]}") }.exceptionOrNull()
        assertTrue("${few?.message}", few is DataError && few.message!!.contains("Only 2 complete rows"))
        assertTrue(runCatching { app.localmind.assistant.data.econ.DeskPrices.dataset(bundle, listOf("NOPE")) }.exceptionOrNull() is DataError)
    }

    @Test
    fun `the workspace's model, chips and all`() {
        val data = EconData.csv(longley)
        // What HC3 changes for the full model (statsmodels: year p 0.0030 classic, 0.0788 HC3).
        val f = "y ~ x1 + x2 + x3 + x4 + x5 + x6"
        val flips = Models.flips(Models.fit(data, f, Ols.Errors.HC3), Models.fit(data, f, Ols.Errors.CLASSIC))
        assertEquals(listOf("Intercept", "x6"), flips.map { it.term })
        assertTrue(near(flips[1].before, 0.00303680324886537, 1e-6) && near(flips[1].after, 0.07878533121980656, 1e-6))
        // Chips.
        assertEquals(listOf("x1", "log(x2)", "C(g, ref = \"a + b\")", "x3:x4"), Models.terms("y ~ x1 + log(x2) + C(g, ref = \"a + b\") + x3:x4"))
        assertEquals("y ~ x1 + x2", Models.withTerm("y ~ x1", "x2"))
        assertEquals("y ~ x1", Models.withTerm("y ~ x1", "x1"))
        assertEquals("y ~ 1", Models.withoutTerm("y ~ x1", "x1"))
        assertEquals("x2 ~ x1 + y", Models.withTerm(Models.explaining("y ~ x1 + x2", "x2"), "y"))
        assertEquals("y ~ x1 + x2 + x3", Models.starter(data))
        assertTrue(Models.usable(data, "y ~ x1") && !Models.usable(data, "y ~ nope"))
        // Clustered by a number column, a row with no group left out.
        val g = DoubleArray(16) { if (it == 0) Double.NaN else (it / 4).toDouble() }
        val withG = data.copy(columns = data.columns + app.localmind.assistant.domain.econ.Column("g", g, null))
        val c = Models.fit(withG, "y ~ x2", Ols.Errors.CLUSTER, cluster = "g")
        assertEquals(15, c.n)
        assertEquals(4, c.clusters)
        assertTrue(runCatching { Models.fit(withG, "y ~ x2", Ols.Errors.CLUSTER) }.exceptionOrNull() is DataError)
        // Fitted values and residuals as columns, missing where the model wasn't used.
        val fit = Models.fit(withG, "y ~ x2", Ols.Errors.CLASSIC, filter = "x6 >= 1950")
        val (more, said) = Models.withPredictions(withG, fit)
        assertEquals("Added yhat and resid", said)
        val hat = more.column("yhat")!!.numbers!!
        val res = more.column("resid")!!.numbers!!
        assertTrue(hat[0].isNaN() && !hat[3].isNaN())
        assertTrue(near(hat[3] + res[3], 61187.0))
        assertEquals("yhat2", Models.withPredictions(more, fit).first.columns.dropLast(1).last().name)
        val line = Models.deskLine(Models.fit(data, f, Ols.Errors.HC3), "Longley")
        assertTrue(line, line.length <= 300 && line.startsWith("Econometrics: y ~") && line.contains("Robust HC3"))
        assertTrue(Models.tutorPrompt(fit, "Longley").contains("Coefficient | Estimate"))
        assertTrue(runCatching { Models.fit(data, " ", Ols.Errors.CLASSIC) }.exceptionOrNull() is DataError)
    }

    @Test
    fun `plots — histogram, Q-Q and thinning`() {
        val h = Describe.histogram(DoubleArray(16) { it.toDouble() })!!
        assertEquals(5, h.counts.size)
        assertEquals(16, h.counts.sum())
        assertEquals(1, Describe.histogram(DoubleArray(4) { 2.0 })!!.counts.size)
        assertNull(Describe.histogram(doubleArrayOf(1.0, Double.NaN)))
        // R: qqnorm on 16 points starts at qnorm(0.5/16) = -1.8627.
        val fit = Ols.fit(Formula.design(EconData.csv(longley), "y ~ x1 + x2 + x3 + x4 + x5 + x6"))
        val q = Describe.qq(fit.residuals, fit.residualSe)
        assertEquals(16, q.size)
        assertTrue(near(q[0].first, -1.8627318674216515, 1e-6))
        assertTrue(near(q[0].second, -1.3452817511610122, 1e-6))
        val t = Describe.thin(100_000)
        assertEquals(3_000, t.size)
        assertEquals(0, t.first()); assertEquals(99_999, t.last())
        assertEquals(10, Describe.thin(10).size)
    }

    @Test
    fun `a CSV for a spreadsheet keeps formulas as text`() {
        val d = EconData.csv("name,x\n=HYPERLINK(\"x\"),1\n+1+2,2\n@SUM(A1),3\n-abc,4\n-5 apples,5\nplain,6\n")
        val kept = EconData.toCsv(d)
        val sheet = EconData.toCsv(d, spreadsheet = true)
        // The app's own copy reads back exactly.
        assertEquals(d.column("name")!!.text, EconData.csv(kept).column("name")!!.text)
        val names = EconData.csv(sheet).column("name")!!.text!!
        assertEquals(listOf("'=HYPERLINK(\"x\")", "'+1+2", "'@SUM(A1)", "'-abc", "-5 apples", "plain"), names)
        assertTrue(runCatching { EconData.csv("a\n1\n2\n", limit = 3) }.exceptionOrNull() is DataError)
        assertTrue(Models.tutorPrompt(Ols.fit(Formula.design(EconData.csv(longley), "y ~ x2")), "").contains("```\nModel: y ~ x2"))
    }
}
