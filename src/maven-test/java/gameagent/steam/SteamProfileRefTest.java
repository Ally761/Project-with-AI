package gameagent.steam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SteamProfileRefTest {
    @Test void acceptsVanityName() throws Exception {
        assertEquals(new SteamProfileRef(SteamProfileRef.Kind.VANITY, "my_player"), SteamProfileRef.parse("my_player"));
    }

    @Test void acceptsVanityUrlWithOptionalSlashAndCase() throws Exception {
        assertEquals("/id/Player-1", SteamProfileRef.parse("HTTPS://WWW.STEAMCOMMUNITY.COM/id/Player-1/").communityPath());
    }

    @Test void acceptsSteamIdAndIdUrl() throws Exception {
        String id = "76561198000000001";
        assertEquals(new SteamProfileRef(SteamProfileRef.Kind.STEAM_ID, id), SteamProfileRef.parse(id));
        assertEquals("/profiles/" + id, SteamProfileRef.parse("steamcommunity.com/profiles/" + id).communityPath());
    }

    @Test void stripsCommonPastedWrappers() throws Exception {
        assertEquals("/id/player", SteamProfileRef.parse("<https://steamcommunity.com/id/player/>").communityPath());
    }

    @Test void rejectsOtherHostsAndJavascriptLikeInputs() {
        assertThrows(SteamProfileException.class, () -> SteamProfileRef.parse("https://example.com/id/player"));
        assertThrows(SteamProfileException.class, () -> SteamProfileRef.parse("javascript:alert(1)"));
    }

    @Test void rejectsMalformedIdAndVanityValues() {
        assertThrows(SteamProfileException.class, () -> SteamProfileRef.parse("steamcommunity.com/profiles/123"));
        assertThrows(SteamProfileException.class, () -> SteamProfileRef.parse("x"));
    }
}
