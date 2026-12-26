package app.localmind.assistant

import app.localmind.assistant.domain.bench.Bench
import app.localmind.assistant.domain.bench.BenchBackend
import app.localmind.assistant.domain.bench.BenchRun
import app.localmind.assistant.domain.bench.BenchTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.38: Vulkan is used for a model only when the benchmark shows it clearly quicker. */
class VulkanUnitTests {

    private fun run(
        backend: String, read: Double, write: Double, model: String = "g.gguf", fellBack: Boolean = false,
        longRead: Double = read, longWrite: Double = write
    ) = BenchRun("id", 0, model, "Gemma", backend, 4, 600, read, write, 1.0, 3000, 2.0, "Tab S11 Ultra", fellBack, 2500, longRead, longWrite)

    @Test
    fun `a turn's time counts reading and writing`() {
        // 600 tokens at 100/s and 200 at 10/s.
        assertEquals(26.0, Bench.turnSeconds(run("CPU", 100.0, 10.0)), 1e-9)
        assertTrue(Bench.turnSeconds(run("CPU", 0.0, 10.0)).isInfinite())
    }

    @Test
    fun `Vulkan wins only when a turn is at least ten percent quicker`() {
        val cpu = run("CPU", 60.0, 12.0) // 10 + 16.67 = 26.7 s
        assertTrue(Bench.vulkanWins(cpu, run("Vulkan", 300.0, 12.0))) // 2 + 16.7 = 18.7 s
        assertFalse(Bench.vulkanWins(cpu, run("Vulkan", 66.0, 12.5))) // 9.1 + 16 = 25.1 s: under the margin
        // Quick reading doesn't make up for slow writing.
        assertFalse(Bench.vulkanWins(cpu, run("Vulkan", 600.0, 7.0)))
    }

    @Test
    fun `both turns count, and neither may be slower`() {
        val cpu = run("CPU", 60.0, 12.0)
        // No long turn timed: no verdict.
        assertFalse(Bench.vulkanWins(cpu, run("Vulkan", 300.0, 20.0, longRead = 0.0)))
        // Quicker at a short turn, slower at a long one: no.
        assertFalse(Bench.vulkanWins(cpu, run("Vulkan", 300.0, 20.0, longRead = 40.0, longWrite = 8.0)))
        // Quicker at both, well over the margin: yes.
        assertTrue(Bench.vulkanWins(cpu, run("Vulkan", 300.0, 14.0, longRead = 280.0, longWrite = 13.0)))
    }

    @Test
    fun `the long prompt is several times the short one`() {
        assertTrue(Bench.LONG_PROMPT.length > Bench.PROMPT.length * 4)
        assertTrue(Bench.LONG_PROMPT.startsWith(Bench.PROMPT.substringBefore("\n\n")))
    }

    @Test
    fun `a run that fell back, or of another model, or not on Vulkan, never wins`() {
        val cpu = run("CPU", 60.0, 12.0)
        assertFalse(Bench.vulkanWins(cpu, run("Vulkan", 300.0, 20.0, fellBack = true)))
        assertFalse(Bench.vulkanWins(cpu, run("Vulkan", 300.0, 20.0, model = "q.gguf")))
        assertFalse(Bench.vulkanWins(cpu, run("GPU", 300.0, 20.0)))
    }

    @Test
    fun `a Vulkan timing is kept as Vulkan, and asking for it without getting it is a fallback`() {
        val t = BenchTiming(onGpu = true, threads = 4, promptTokens = 600, readTps = listOf(300.0), writeTps = listOf(15.0), loadMillis = 2000, memoryMb = 3000, vulkan = true)
        val r = Bench.run("a", 0, "g.gguf", "Gemma", BenchBackend.VULKAN, t, "Tab S11 Ultra")
        assertEquals("Vulkan", r.backend)
        assertEquals("Vulkan", Bench.where(r))
        assertFalse(r.fellBack)
        val cpu = Bench.run("b", 0, "g.gguf", "Gemma", BenchBackend.VULKAN, t.copy(onGpu = false, vulkan = false), "x")
        assertTrue(cpu.fellBack)
        assertEquals("CPU · 4", Bench.where(cpu))
    }
}
