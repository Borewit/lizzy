package io.github.borewit.lizzy.playlist.m3u;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("M3U read and write back")
public class M3uRoundTripTests {

  @Test
  @DisplayName("An Extension M3U keeps its header, titles and lengths")
  public void keepExtensionM3U() throws IOException {
    final String content = lines(
      "#EXTM3U",
      "#EXTINF:123,Artist - Title",
      "first.mp3",
      "#EXTINF:-1,Radio station",
      "http://example.com/stream",
      "#EXTINF:45,Other, with comma",
      "third.mp3");

    final M3U m3u = read(content);

    assertTrue(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(content, write(m3u));
  }

  @Test
  @DisplayName("A plain M3U stays a plain M3U")
  public void keepPlainM3U() throws IOException {
    final String content = lines("first.mp3", "second.mp3");

    final M3U m3u = read(content);

    assertFalse(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(content, write(m3u));
  }

  @Test
  @DisplayName("An entry without #EXTINF directive in an Extension M3U gets none")
  public void keepEntryWithoutDirective() throws IOException {
    final String content = lines(
      "#EXTM3U",
      "#EXTINF:123,Artist - Title",
      "first.mp3",
      "second.mp3");

    assertEquals(content, write(read(content)));
  }

  @Test
  @DisplayName("A playlist with #EXTINF directives, but without header, is an Extension M3U")
  public void detectExtensionM3UWithoutHeader() throws IOException {
    final M3U m3u = read(lines("#EXTINF:123,Artist - Title", "first.mp3"));

    assertTrue(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(lines("#EXTM3U", "#EXTINF:123,Artist - Title", "first.mp3"), write(m3u));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("The header is recognised in any case")
  @ValueSource(strings = {"#EXTM3U", "#extm3u"})
  public void detectHeader(final String header) throws IOException {
    final M3U m3u = read(lines(header, "first.mp3"));

    assertTrue(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(lines("#EXTM3U", "first.mp3"), write(m3u));
  }

  @Test
  @DisplayName("The attributes of the header are kept")
  public void keepHeaderAttributes() throws IOException {
    final String content = lines("#EXTM3U url-tvg=\"http://example.com/guide.xml\"", "first.mp3");
    final M3U m3u = read(content);

    assertTrue(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals("url-tvg=\"http://example.com/guide.xml\"", m3u.getHeaderAttributes(), "Header attributes");
    assertEquals(content, write(m3u));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("Other directives do not make an Extension M3U, and are kept")
  @ValueSource(strings = {"# A comment", "#EXTM3UX", "#EXTINFOTHER,Comment", "#EXTINFO:123,Comment", "#EXTVLCOPT:network-caching=1000"})
  public void keepOtherDirectives(final String directive) throws IOException {
    final String content = lines(directive, "first.mp3");
    final M3U m3u = read(content);

    assertFalse(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(Arrays.asList(directive), m3u.getHeaderDirectives(), "Header directives");
    assertEquals(content, write(m3u));
  }

  @Test
  @DisplayName("The header is recognised behind a comment, and a repeated header is kept as a directive")
  public void detectHeaderBehindComment() throws IOException {
    final M3U m3u = read(lines("# A comment", "#EXTM3U url-tvg=\"guide.xml\"", "#EXTM3U", "first.mp3"));

    assertTrue(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals("url-tvg=\"guide.xml\"", m3u.getHeaderAttributes(), "Header attributes");
    assertEquals(Arrays.asList("# A comment", "#EXTM3U"), m3u.getHeaderDirectives(), "Header directives");
    final String written = write(m3u);
    assertEquals(lines("#EXTM3U url-tvg=\"guide.xml\"", "# A comment", "#EXTM3U", "first.mp3"), written);
    assertEquals(written, write(read(written)), "Written again");
  }

  @Test
  @DisplayName("An IPTV playlist is written back as it has been read")
  public void keepIptvPlaylist() throws IOException {
    final String content = lines(
      "#EXTM3U url-tvg=\"http://example.com/guide.xml\"",
      "#PLAYLIST:Channels",
      "#EXTINF:-1 tvg-id=\"news\" tvg-logo=\"http://example.com/news.png\" group-title=\"News, sport\",News channel",
      "#EXTGRP:News",
      "#EXTVLCOPT:network-caching=1000",
      "http://example.com/news.m3u8",
      "#EXTINF:-1 tvg-id=\"film\",Film channel",
      "http://example.com/film.m3u8",
      "#EXT-X-ENDLIST");
    final M3U m3u = read(content);

    assertEquals(Arrays.asList("#PLAYLIST:Channels"), m3u.getHeaderDirectives(), "Header directives");
    assertEquals(Arrays.asList("#EXT-X-ENDLIST"), m3u.getFooterDirectives(), "Footer directives");
    final Resource news = m3u.getResources().get(0);
    assertEquals("News channel", news.getName(), "Name");
    assertEquals(-1L, news.getLength(), "Length");
    assertEquals("tvg-id=\"news\" tvg-logo=\"http://example.com/news.png\" group-title=\"News, sport\"", news.getAttributes(), "Attributes");
    assertEquals(Arrays.asList("#EXTGRP:News", "#EXTVLCOPT:network-caching=1000"), news.getDirectives(), "Directives");
    assertEquals(Arrays.asList(), m3u.getResources().get(1).getDirectives(), "Directives of the second entry");
    assertEquals(content, write(m3u));
  }

  @Test
  @DisplayName("Directives which precede the #EXTINF directive of an entry are kept with that entry")
  public void keepDirectivesBeforeExtInf() throws IOException {
    final M3U m3u = read(lines("#EXTM3U", "#EXTINF:1,First", "first.mp3", "#EXTALB:Album", "#EXTINF:2,Second", "#EXTART:Artist", "second.mp3"));

    assertEquals(Arrays.asList("#EXTALB:Album", "#EXTART:Artist"), m3u.getResources().get(1).getDirectives(), "Directives");
    assertEquals(
      lines("#EXTM3U", "#EXTINF:1,First", "first.mp3", "#EXTINF:2,Second", "#EXTALB:Album", "#EXTART:Artist", "second.mp3"),
      write(m3u));
  }

  @Test
  @DisplayName("Removing an entry removes its directives")
  public void removeEntryWithDirectives() throws IOException {
    final M3U m3u = read(lines("#EXTM3U", "#EXTINF:1,First", "#EXTVLCOPT:start-time=5", "first.mp3", "#EXTINF:2,Second", "second.mp3"));

    m3u.getResources().remove(0);

    assertEquals(lines("#EXTM3U", "#EXTINF:2,Second", "second.mp3"), write(m3u));
  }

  @Test
  @DisplayName("A directive which is not a comment is written as a comment, not as an entry")
  public void writeDirectiveAsComment() throws IOException {
    final M3U m3u = read(lines("first.mp3"));
    m3u.getHeaderDirectives().add("PLAYLIST:Mine\nsecond.mp3");

    assertEquals(lines("#PLAYLIST:Mine", "#second.mp3", "first.mp3"), write(m3u));
    assertEquals(1, read(write(m3u)).getResources().size(), "Number of entries read back");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("Attributes which would change the name of the entry are rejected")
  @ValueSource(strings = {"tvg-id=\"a\",b", "tvg-id=\"a", "a\nb"})
  public void rejectAttributes(final String attributes) {
    assertThrows(IllegalArgumentException.class, () -> new Resource().setAttributes(attributes));
  }

  @Test
  @DisplayName("Attributes with a quote which is not closed are left out, the entry is read")
  public void readUnbalancedAttributes() throws IOException {
    final M3U m3u = read(lines("#EXTM3U", "#EXTINF:-1 tvg-id=\"a,Title", "first.mp3"));

    assertNull(m3u.getResources().get(0).getAttributes(), "Attributes");
    assertEquals("Title", m3u.getResources().get(0).getName(), "Name");
  }

  @Test
  @DisplayName("A length without title is written with the location as title")
  public void writeLengthWithoutTitle() throws IOException {
    final M3U m3u = read(lines("#EXTM3U", "#EXTINF:123", "first.mp3"));

    assertEquals(lines("#EXTM3U", "#EXTINF:123,first.mp3", "first.mp3"), write(m3u));
  }

  private static M3U read(final String content) throws IOException {
    return (M3U) new M3UProvider().readFrom(new ByteArrayInputStream(content.getBytes(StandardCharsets.ISO_8859_1)));
  }

  private static String write(final M3U m3u) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    m3u.writeTo(out);
    return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
  }

  private static String lines(final String... lines) {
    final StringBuilder sb = new StringBuilder();
    for (String line : lines) {
      sb.append(line).append(System.lineSeparator());
    }
    return sb.toString();
  }
}
