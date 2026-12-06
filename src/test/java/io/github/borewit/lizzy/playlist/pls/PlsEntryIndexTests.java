package io.github.borewit.lizzy.playlist.pls;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("PLS entry index")
public class PlsEntryIndexTests {

  @Test
  @DisplayName("Entries are read by their index, which starts at 1")
  public void readEntries() throws IOException {
    final PLS pls = read("[playlist]\nFile2=second.mp3\nTitle2=Second\nLength2=20\nFile1=first.mp3\nNumberOfEntries=2\nVersion=2\n");

    assertNotNull(pls, "Playlist read");
    assertEquals(2, pls.getResources().size(), "Number of entries");
    assertEquals("first.mp3", pls.getResources().get(0).getLocation());
    assertEquals("second.mp3", pls.getResources().get(1).getLocation());
    assertEquals("Second", pls.getResources().get(1).getName());
    assertEquals(20L, pls.getResources().get(1).getLength());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("An entry index which is not a positive number is malformed")
  @ValueSource(strings = {"File0=a.mp3", "Title0=a", "Length0=1", "File-1=a.mp3", "Title-5=a", "Length-2=1", "Filex=a.mp3", "File=a.mp3"})
  public void rejectInvalidIndex(final String entry) throws IOException {
    assertNull(read("[playlist]\n" + entry + "\n"), "Playlist read");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A very large entry index is malformed, and does not create that many entries")
  @ValueSource(strings = {"File1000001=a.mp3", "Title2147483647=a", "Length999999999=1", "File99999999999999999999=a.mp3"})
  public void rejectHugeIndex(final String entry) throws IOException {
    assertNull(read("[playlist]\n" + entry + "\n"), "Playlist read");
  }

  @Test
  @DisplayName("The highest entry index is accepted")
  public void acceptHighestIndex() throws IOException {
    final PLS pls = read("[playlist]\nFile" + PLSProvider.MAX_ENTRIES + "=last.mp3\n");

    assertNotNull(pls, "Playlist read");
    assertEquals(PLSProvider.MAX_ENTRIES, pls.getResources().size(), "Number of entries");
  }

  private static PLS read(final String content) throws IOException {
    return (PLS) new PLSProvider().readFrom(new ByteArrayInputStream(content.getBytes(StandardCharsets.ISO_8859_1)));
  }
}
