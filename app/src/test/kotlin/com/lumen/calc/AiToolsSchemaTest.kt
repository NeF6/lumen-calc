package com.lumen.calc

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiToolsSchemaTest {
    @Test
    fun everyToolSchemaIsValidJson() {
        val tools = aiToolsJson(ALL_AI_TOOLS.toSet())
        assertEquals(ALL_AI_TOOLS.size, tools.length())
        val names = mutableSetOf<String>()
        for (i in 0 until tools.length()) {
            val tool = tools.getJSONObject(i)
            assertEquals("function", tool.optString("type"))
            val fn = tool.getJSONObject("function")
            val name = fn.getString("name")
            names.add(name)
            assertTrue("parameters must be an object", fn.getJSONObject("parameters").optString("type") == "object")
            assertTrue("description must not be blank", fn.optString("description").isNotBlank())
        }
        assertEquals(ALL_AI_TOOLS.toSet(), names)
    }

    @Test
    fun getVocabularySchemaKeepsItsClosingBraces() {
        val tools = aiToolsJson(setOf("get_vocabulary"))
        val tool = tools.getJSONObject(0)
        val params = tool.getJSONObject("function").getJSONObject("parameters")
        assertTrue(params.getJSONObject("properties").has("filter"))
        assertTrue(params.getJSONObject("properties").has("limit"))
        assertTrue(params.getJSONObject("properties").has("tag"))
    }
}
