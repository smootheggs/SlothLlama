package app.slothlobster

import app.slothlobster.jobs.ModelFetch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.15: model orders name a Hugging Face repository and files, and nothing else. */
class ModelFetchTests {

    @Test
    fun `an order is read as words, JSON or a link`() {
        val a = ModelFetch.parse("unsloth/Qwen3.5-4B-GGUF Qwen3.5-4B-Q4_K_M.gguf mmproj-F16.gguf")!!
        assertEquals("unsloth/Qwen3.5-4B-GGUF", a.repo)
        assertEquals("Qwen3.5-4B-Q4_K_M.gguf", a.file)
        assertEquals("mmproj-F16.gguf", a.vision)
        val j = ModelFetch.parse("{\"repo\": \"unsloth/gemma-4-E4B-it-GGUF\", \"file\": \"gemma-4-E4B-it-Q4_K_M.gguf\"}")!!
        assertEquals("gemma-4-E4B-it-Q4_K_M.gguf", j.file)
        assertNull(j.vision)
        val l = ModelFetch.parse("https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/blob/main/Qwen3.5-4B-Q4_K_M.gguf")!!
        assertEquals("unsloth/Qwen3.5-4B-GGUF", l.repo)
        assertEquals("Qwen3.5-4B-Q4_K_M.gguf", l.file)
        // A repository alone asks for its list.
        assertNull(ModelFetch.parse("unsloth/Qwen3.5-4B-GGUF")!!.file)
    }

    @Test
    fun `nothing but a plain repository and gguf paths gets through`() {
        assertNull(ModelFetch.parse("https://evil.example/unsloth/x model.gguf"))
        assertNull(ModelFetch.parse("unsloth/../etc model.gguf"))
        assertNull(ModelFetch.parse("unsloth/Qwen ../../secret.gguf"))
        assertNull(ModelFetch.parse("unsloth/Qwen model.exe"))
        assertNull(ModelFetch.parse("unsloth/Qwen dir/./model.gguf"))
        assertNull(ModelFetch.parse("just-a-name"))
        assertNull(ModelFetch.parse("unsloth/Qwen same.gguf same.gguf"))
        assertTrue(ModelFetch.validPath("Q4_K_M/Qwen3.5-4B-Q4_K_M.gguf"))
        // One part of a split model isn't a model, so it isn't fetched.
        assertFalse(ModelFetch.validPath("Q4_K_M/Qwen3.5-4B-Q4_K_M-00001-of-00002.gguf"))
        assertNull(ModelFetch.parse("unsloth/Qwen big-00001-of-00003.gguf"))
        assertEquals("model.gguf", ModelFetch.localName("sub/dir/model.gguf"))
    }

    @Test
    fun `Hugging Face's file list gives sizes and the published SHA-256`() {
        val sha = "a".repeat(64)
        val body = """[
            {"type":"file","path":"Qwen3.5-4B-Q4_K_M.gguf","size":135,"oid":"x","lfs":{"oid":"$sha","size":2700000000,"pointerSize":135}},
            {"type":"file","path":"mmproj-F16.gguf","size":134,"oid":"y","lfs":{"oid":"${"b".repeat(64)}","size":670000000,"pointerSize":134}},
            {"type":"file","path":"README.md","size":5000,"oid":"readme"},
            {"type":"directory","path":"Q8_0","size":0,"oid":"d"},
            {"type":"file","path":"big-00001-of-00003.gguf","size":1,"lfs":{"oid":"${"c".repeat(64)}","size":9}}
        ]"""
        val tree = ModelFetch.parseTree(body)
        assertEquals(4, tree.size)
        val model = tree.first { it.path == "Qwen3.5-4B-Q4_K_M.gguf" }
        assertEquals(2_700_000_000L, model.size)
        assertEquals(sha, model.sha256)
        assertNull(tree.first { it.path == "README.md" }.sha256)
        val listed = ModelFetch.ggufs(tree)
        assertEquals(listOf("Qwen3.5-4B-Q4_K_M.gguf", "mmproj-F16.gguf"), listed.map { it.path })
        assertTrue(listed.last().vision)
        assertFalse(listed.first().vision)
        assertTrue(ModelFetch.parseTree("not json").isEmpty())
    }

    @Test
    fun `urls go to huggingface co only`() {
        assertEquals("https://huggingface.co/api/models/a/b/tree/main?recursive=true", ModelFetch.treeUrl("a/b"))
        assertEquals("https://huggingface.co/a/b/resolve/main/m.gguf", ModelFetch.fileUrl("a/b", "m.gguf"))
        assertEquals("2.1 / 4.6 GB", ModelFetch.progress(2_254_857_830L, 4_939_212_390L))
        listOf("huggingface.co", "cdn-lfs.huggingface.co", "cas-bridge.xethub.hf.co", "HF.CO").forEach { assertTrue(it, ModelFetch.isHuggingFace(it)) }
        listOf("evilhuggingface.co", "huggingface.co.evil.example", "hf.com", "example.com", "").forEach { assertFalse(it, ModelFetch.isHuggingFace(it)) }
    }
}
