package gameagent.news;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

class RssNewsSourceTest {
    @Test void parsesRssAndCleansHtmlAndEntities() throws Exception {
        String xml = "<rss><channel><item><title>Update</title><link>https://example.test/a</link>"
                + "<description>&lt;p&gt;New &lt;b&gt;bosses&lt;/b&gt; &amp;amp; weapons&lt;/p&gt;</description>"
                + "<pubDate>Fri, 13 Nov 2026 10:00:00 GMT</pubDate></item></channel></rss>";
        var items = new RssNewsSource("Test Feed", "unused", url -> xml).fetch();
        assertEquals(1, items.size());
        assertEquals("New bosses & weapons", items.get(0).summary());
        assertEquals("Test Feed", items.get(0).source());
        assertTrue(items.get(0).published() != null);
    }

    @Test void parsesAtomAlternateLinkAndDropsEntriesWithoutLinks() throws Exception {
        String xml = "<feed xmlns=\"http://www.w3.org/2005/Atom\"><entry><title>Story</title>"
                + "<link rel=\"self\" href=\"https://example.test/self\"/><link rel=\"alternate\" href=\"https://example.test/story\"/>"
                + "<summary>Summary</summary></entry><entry><title>No link</title></entry></feed>";
        var items = new RssNewsSource("Atom", "unused", url -> xml).fetch();
        assertEquals(1, items.size());
        assertEquals("https://example.test/story", items.get(0).link());
    }

    @Test void wrapsFetcherFailuresWithFeedName() {
        RssNewsSource source = new RssNewsSource("Unavailable", "unused", url -> { throw new IOException("offline"); });
        NewsException error = assertThrows(NewsException.class, source::fetch);
        assertTrue(error.getMessage().contains("Unavailable"));
        assertTrue(error.getMessage().contains("offline"));
    }

    @Test void dropsItemsThatDoNotHaveRequiredTitleAndLink() throws Exception {
        RssNewsSource source = new RssNewsSource("Incomplete", "unused",
                url -> "<rss><channel><item><title>Missing link</title></item></channel></rss>");
        assertTrue(source.fetch().isEmpty());
    }
}
