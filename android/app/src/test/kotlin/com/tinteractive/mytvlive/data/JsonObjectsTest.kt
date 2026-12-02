// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.StringReader

class JsonObjectsTest {
    private fun names(json: String): List<String> {
        val out = ArrayList<String>()
        JsonObjects.forEach(StringReader(json)) { out += it.optString("name") }
        return out
    }

    @Test fun readsEveryObject() {
        assertEquals(listOf("A", "B {x}", "C"), names("""[{"name":"A"}, {"name":"B {x}","n":[1,{"y":2}]},{"name":"C"}]"""))
    }

    @Test fun mindsQuotesAndEscapesInStrings() {
        assertEquals(listOf("say \"hi\" ]}", "D\\"), names("""[ {"name":"say \"hi\" ]}"} , {"name":"D\\"} ]"""))
    }

    @Test fun emptyAndObjectMeanNone() {
        assertEquals(emptyList<String>(), names("[]"))
        assertEquals(emptyList<String>(), names("  {}"))
        assertEquals(emptyList<String>(), names("{\"user_info\":{}}"))
    }

    @Test fun skipsValuesThatAreNotObjects() {
        assertEquals(listOf("A", "B"), names("""[1, "x,]", null, [2,3], {"name":"A"}, true, {"name":"B"}]"""))
    }

    @Test fun refusesWhatIsNotJson() {
        assertThrows(org.json.JSONException::class.java) { names("<html>error</html>") }
    }

    @Test fun manyChannels() {
        val json = (1..50_000).joinToString(",", "[", "]") { """{"stream_id":$it,"name":"Channel $it","category_id":"1"}""" }
        var n = 0
        JsonObjects.forEach(StringReader(json)) { n++ }
        assertEquals(50_000, n)
    }
}
