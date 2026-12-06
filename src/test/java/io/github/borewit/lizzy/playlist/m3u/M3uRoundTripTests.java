package io.github.borewit.lizzy.playlist.m3u;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
  @DisplayName("The header is recognised in any case, and with attributes")
  @ValueSource(strings = {"#EXTM3U", "#extm3u", "#EXTM3U url-tvg=\"http://example.com/guide.xml\""})
  public void detectHeader(final String header) throws IOException {
    final M3U m3u = read(lines(header, "first.mp3"));

    assertTrue(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(lines("#EXTM3U", "first.mp3"), write(m3u));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("Other directives do not make an Extension M3U")
  @ValueSource(strings = {"# A comment", "#EXTM3UX", "#EXTINFOTHER,Comment", "#EXTINFO:123,Comment", "#EXTVLCOPT:network-caching=1000"})
  public void ignoreOtherDirectives(final String directive) throws IOException {
    final M3U m3u = read(lines(directive, "first.mp3"));

    assertFalse(m3u.isExtensionM3U(), "Extension M3U");
    assertEquals(lines("first.mp3"), write(m3u));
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
