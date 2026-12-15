package gameagent.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class JsonUtilityTest {
    @Test void parsesNestedStructuresAndNulls() throws Exception {
        Map<String, Object> obj = Json.parseObject("{\"items\":[true,null,{\"x\":2}],\"text\":\"a\\nb\"}");
        assertEquals(3, Json.list(obj, "items").size());
        assertEquals("a\nb", Json.str(obj, "text"));
        assertEquals(2, Json.integer(Json.asObject(Json.list(obj, "items").get(2)), "x", 0));
    }

    @Test void rejectsTrailingInputAndWrongRootTypes() {
        assertThrows(JsonException.class, () -> Json.parse("{} trailing"));
        assertThrows(JsonException.class, () -> Json.parseObject("[1,2]"));
    }

    @Test void extractsOnlyTheOuterObjectFromModelChatter() throws Exception {
        assertEquals("yes", Json.str(Json.parseLenientObject("Answer: ```json\n{\"ok\":\"yes\"}\n```"), "ok"));
    }

    @Test void typedHelpersUseDefaultsAndSkipNonStringArrayMembers() throws Exception {
        Map<String, Object> obj = Json.parseObject("{\"x\":\"bad\",\"flag\":1,\"values\":[\"a\",2,\"b\"]}");
        assertEquals(7, Json.integer(obj, "x", 7));
        assertFalse(Json.bool(obj, "flag", false));
        assertEquals(List.of("a", "b"), Json.strList(obj, "values"));
        assertEquals(0, Json.list(obj, "missing").size());
    }

    @Test void serializesControlCharactersAndEscapes() throws Exception {
        String encoded = Json.stringify(Map.of("quote", "x\"y", "line", "a\nb"));
        Map<String, Object> decoded = Json.parseObject(encoded);
        assertEquals("x\"y", decoded.get("quote"));
        assertEquals("a\nb", decoded.get("line"));
        assertTrue(encoded.contains("\\n"));
    }

    @Test void listAndObjectHelpersRejectIncompatibleTypesSafely() throws Exception {
        Map<String, Object> obj = Json.parseObject("{\"value\":\"str\"}");
        assertEquals(null, Json.obj(obj, "value"));
        assertEquals(List.of("str"), Json.strList(obj, "value"));
    }
}
