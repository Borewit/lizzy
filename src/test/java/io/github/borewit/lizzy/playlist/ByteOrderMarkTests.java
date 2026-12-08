package io.github.borewit.lizzy.playlist;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("Byte order mark in text based playlist formats")
public class ByteOrderMarkTests {

  private static final String LOCATION = "café Ж.mp3";

  @ParameterizedTest(name = "{0} as {1}")
  @DisplayName("A playlist with a byte order mark is read in the text encoding the mark tells")
  @CsvSource({
    "pls, UTF-8", "pls, UTF-16LE", "pls, UTF-16BE",
    "mpcpl, UTF-8", "mpcpl, UTF-16LE", "mpcpl, UTF-16BE",
    "plp, UTF-8", "plp, UTF-16LE", "plp, UTF-16BE"})
  public void readWithByteOrderMark(final String providerId, final String charsetName) throws IOException {
    final byte[] playlist = ("﻿" + text(providerId)).getBytes(Charset.forName(charsetName));

    assertEquals(LOCATION, readLocation(providerId, playlist));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist without byte order mark is read in the text encoding of its format")
  @CsvSource({"pls, UTF-8", "mpcpl, UTF-8", "plp, UTF-16LE"})
  public void readWithoutByteOrderMark(final String providerId, final String charsetName) throws IOException {
    assertEquals(LOCATION, readLocation(providerId, text(providerId).getBytes(Charset.forName(charsetName))));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist without byte order mark which is not valid UTF-8 is read as windows-1252")
  @CsvSource({"pls", "mpcpl"})
  public void readWindows1252(final String providerId) throws IOException {
    final String location = "\u201Ccaf\u00e9\u201D \u2013 \u20AC.mp3";
    final byte[] playlist = text(providerId).replace(LOCATION, location).getBytes(Charset.forName("windows-1252"));

    assertEquals(location, readLocation(providerId, playlist));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist written by Lizzy is read back")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void writeAndReadBack(final String providerId) throws IOException {
    final SpecificPlaylistProvider provider = SpecificPlaylistFactory.getInstance().findProviderById(providerId);
    final SpecificPlaylist specificPlaylist = provider.readFrom(new ByteArrayInputStream(("﻿" + text(providerId)).getBytes(StandardCharsets.UTF_8)));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    provider.toSpecificPlaylist(specificPlaylist.toPlaylist()).writeTo(out);

    assertEquals(LOCATION, readLocation(providerId, out.toByteArray()));
  }

  private static String text(final String providerId) {
    switch (providerId) {
      case "pls":
        return "[playlist]\r\nFile1=" + LOCATION + "\r\nNumberOfEntries=1\r\nVersion=2\r\n";
      case "mpcpl":
        return "MPCPLAYLIST\r\n1,type,0\r\n1,filename," + LOCATION + "\r\n";
      case "plp":
        return "PLP PLAYLIST\r\nVERSION 1.20\r\n\r\nHARP, " + LOCATION + "\r\n";
      default:
        throw new IllegalArgumentException(providerId);
    }
  }

  private static String readLocation(final String providerId, final byte[] content) throws IOException {
    final SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().findProviderById(providerId).readFrom(new ByteArrayInputStream(content));
    assertNotNull(specificPlaylist, "Playlist read");
    final Playlist playlist = specificPlaylist.toPlaylist();
    assertEquals(1, playlist.getRootSequence().getComponentsNumber(), "Number of entries");
    return ((Media) playlist.getRootSequence().getComponents().get(0)).getSource().toString();
  }
}
