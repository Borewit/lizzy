package io.github.borewit.lizzy.playlist.m3u;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("M3U #EXTINF directive")
public class M3uExtInfTests {

  @ParameterizedTest(name = "{0}")
  @DisplayName("Read the duration and title")
  @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
    "#EXTINF:123,Artist - Title                                            | 123 | Artist - Title",
    "#EXTINF:123, Artist - Title, live                                     | 123 | Artist - Title, live",
    "#extinf:123,Artist - Title                                            | 123 | Artist - Title",
    "#EXTINF:123.4,Artist - Title                                          | 123 | Artist - Title",
    "#EXTINF:123.5,Artist - Title                                          | 124 | Artist - Title",
    "#EXTINF:9.009,                                                        | 9   |",
    "#EXTINF:-1,Radio station                                              | -1  | Radio station",
    "#EXTINF:0,Artist - Title                                              | 0   | Artist - Title",
    "#EXTINF:-1 tvg-id=\"news\" group-title=\"News\",Channel 1             | -1  | Channel 1",
    "#EXTINF:-1 tvg-name=\"One, Two\" group-title=\"News, sport\",Channel 1 | -1 | Channel 1",
    "#EXTINF:300 tvg-id=\"x\",Artist - \"Title\", live                     | 300 | Artist - \"Title\", live",
    "#EXTINF:-1 tvg-name=\"unbalanced,Channel 1                            | -1  | Channel 1",
    "#EXTINF:123 tvg-name=\"One, Two\"                                     | 123 |",
    "#EXTINF:123 tvg-name=\"One\"                                          | 123 |",
    "#EXTINF:abc,Artist - Title                                            | -1  | Artist - Title",
    "#EXTINF:,Artist - Title                                               | -1  | Artist - Title",
    "#EXTINF:123                                                           | 123 |",
    "#EXTINF:1e99999,Artist - Title                                        | -1  | Artist - Title",
    "#EXTINF                                                               | -1  |",
    "#EXTINF: 123,Artist - Title                                           | 123 | Artist - Title",
    "#EXTINF,Live:12                                                       | -1  | Live:12",
    "#EXTINF:123,Live: 12                                                  | 123 | Live: 12",
    "#EXTINF:18446744073709552.0,Artist - Title                            | -1  | Artist - Title",
    "#EXTINF:9223372036854775807,Artist - Title                            | -1  | Artist - Title",
    "#EXTINF:9223372036854775,Artist - Title                               | 9223372036854775 | Artist - Title",
    "#EXTINF:9223372036854775.4,Artist - Title                             | -1  | Artist - Title",
    "#EXTINF:NaN,Artist - Title                                            | -1  | Artist - Title",
    "#EXTINF:1e3,Artist - Title                                            | 1000 | Artist - Title",
    "#EXTINF:0.4,Artist - Title                                            | 0   | Artist - Title",
    "#EXTINF:0.5,Artist - Title                                            | 1   | Artist - Title",
    "#EXTINF:1e-100000000,Artist - Title                                   | 0   | Artist - Title",
    "#EXTINF:1e-2147483647,Artist - Title                                  | 0   | Artist - Title",
    "#EXTINF:-1e-2147483647,Artist - Title                                 | -1  | Artist - Title",
    "#EXTINF:1e2147483647,Artist - Title                                   | -1  | Artist - Title",
    "#EXTINF:1e99999999999,Artist - Title                                  | -1  | Artist - Title",
  })
  public void readExtInf(final String extInf, final long expectedLength, final String expectedName) throws IOException {
    final List<Resource> resources = read("#EXTM3U\n" + extInf + "\nsong.mp3\n");

    assertEquals(1, resources.size(), "Number of entries");
    assertEquals("song.mp3", resources.get(0).getLocation(), "Location");
    assertEquals(expectedLength, resources.get(0).getLength(), "Length in seconds");
    assertEquals(expectedName, resources.get(0).getName(), "Name");
  }

  @Test
  @DisplayName("An #EXTINF directive only applies to the next entry")
  public void extInfAppliesToNextEntryOnly() throws IOException {
    final List<Resource> resources = read("#EXTM3U\n#EXTINF:123,First\nfirst.mp3\nsecond.mp3\n");

    assertEquals(2, resources.size(), "Number of entries");
    assertEquals(123, resources.get(0).getLength(), "Length of the first entry");
    assertEquals(-1, resources.get(1).getLength(), "Length of the second entry");
    assertNull(resources.get(1).getName(), "Name of the second entry");
  }

  private static List<Resource> read(final String content) throws IOException {
    try (InputStream in = new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8))) {
      return ((M3U8) new M3U8Provider().readFrom(in)).getResources();
    }
  }
}
