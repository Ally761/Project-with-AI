package gameagent.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.Map;

import org.junit.jupiter.api.Test;

import gameagent.util.Json;

class ProfileUpdateTest {
    @Test
    void parsesValidChangesAndSkipsMalformedEntries() throws Exception {
        var json = Json.parseObject("""
                {"likes":[{"category":"genre","name":"Roguelike"},"Tactical"],
                 "dislikes":[{"category":"tag","name":"Grinding"}],
                 "notes":["short sessions", "  "],
                 "remove":[{"category":"game","name":"Old game"}]}
                """);

        ProfileUpdate update = ProfileUpdate.fromJson(json, "test");

        assertEquals(4, update.changes().size());
        assertEquals(1, update.addNotes().size());
        assertEquals("Roguelike", update.changes().get(0).name());
        assertEquals(ProfileUpdate.Op.REMOVE, update.changes().get(3).op());
        assertFalse(update.isEmpty());
    }
}
