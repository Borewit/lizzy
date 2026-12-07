package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.content.Content;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Text encoding of PLS, MPCPL and PLP playlists")
public class TextPlaylistEncodingTests {

  private static final String LATIN_LOCATION = "café.mp3";
  private static final String CYRILLIC_LOCATION = "Ж.mp3";
  private static final String BYTE_ORDER_MARK = "﻿";

  @ParameterizedTest(name = "{0} as {1}, byte order mark: {2}")
  @DisplayName("A playlist is written in the text encoding it has been read in, with its byte order mark")
  @CsvSource({
    "pls, ISO-8859-1, false", "pls, UTF-8, false", "pls, UTF-8, true", "pls, UTF-16LE, true", "pls, UTF-16BE, true",
    "mpcpl, ISO-8859-1, false", "mpcpl, UTF-8, false", "mpcpl, UTF-8, true", "mpcpl, UTF-16LE, true",
    "plp, UTF-16LE, false", "plp, UTF-16LE, true", "plp, UTF-8, true"})
  public void keepTextEncoding(final String providerId, final String charsetName, final boolean byteOrderMark) throws IOException {
    final Charset charset = Charset.forName(charsetName);
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, LATIN_LOCATION), charset, byteOrderMark));

    assertEquals(charset, playlist.getTextEncoding(), "Text encoding read");
    assertEquals(byteOrderMark, playlist.hasByteOrderMark(), "Byte order mark read");

    final byte[] written = write(playlist);
    final byte[] mark = BYTE_ORDER_MARK.getBytes(charset);
    assertEquals(byteOrderMark, startsWith(written, mark), "Byte order mark written");
    final String writtenText = new String(written, charset);
    assertTrue(writtenText.contains(LATIN_LOCATION), writtenText);

    final AbstractTextPlaylist readBack = read(providerId, written);
    assertEquals(charset, readBack.getTextEncoding(), "Text encoding read back");
    assertEquals(byteOrderMark, readBack.hasByteOrderMark(), "Byte order mark read back");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist which cannot be written in its text encoding is written in the text encoding of its format")
  @CsvSource({"pls, UTF-8", "mpcpl, UTF-8", "plp, UTF-16LE"})
  public void writeUnmappableText(final String providerId, final String formatCharsetName) throws IOException {
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, CYRILLIC_LOCATION), StandardCharsets.UTF_8, true));
    playlist.setTextEncoding(StandardCharsets.ISO_8859_1);

    final String written = new String(write(playlist), Charset.forName(formatCharsetName));

    assertTrue(written.contains(CYRILLIC_LOCATION), written);
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A new playlist is written in the text encoding of its format, without byte order mark")
  @CsvSource({"pls, UTF-8", "mpcpl, UTF-8", "plp, UTF-16LE"})
  public void writeNewPlaylist(final String providerId, final String formatCharsetName) throws IOException {
    final Playlist generic = new Playlist();
    generic.getRootSequence().addComponent(new Media(new Content(CYRILLIC_LOCATION)));
    final AbstractTextPlaylist playlist = (AbstractTextPlaylist) SpecificPlaylistFactory.getInstance().findProviderById(providerId).toSpecificPlaylist(generic);

    assertNull(playlist.getTextEncoding(), "Text encoding");
    assertFalse(playlist.hasByteOrderMark(), "Byte order mark");

    final Charset charset = Charset.forName(formatCharsetName);
    final byte[] written = write(playlist);
    assertFalse(startsWith(written, BYTE_ORDER_MARK.getBytes(charset)), "Byte order mark written");
    assertTrue(new String(written, charset).contains(CYRILLIC_LOCATION), "Location written");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A text encoding which writes a byte order mark itself, is written with at most one byte order mark")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void writeOneByteOrderMark(final String providerId) throws IOException {
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, LATIN_LOCATION), StandardCharsets.UTF_8, true));
    playlist.setTextEncoding(StandardCharsets.UTF_16);
    playlist.setByteOrderMark(false);

    final byte[] withoutMark = write(playlist);
    assertFalse(startsWith(withoutMark, BYTE_ORDER_MARK.getBytes(StandardCharsets.UTF_16BE)), "Byte order mark written");

    playlist.setByteOrderMark(true);
    final byte[] withMark = write(playlist);
    assertArrayEquals((BYTE_ORDER_MARK + new String(withoutMark, StandardCharsets.UTF_16BE)).getBytes(StandardCharsets.UTF_16BE), withMark);
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A text encoding which can only be used for reading is rejected")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void rejectReadOnlyTextEncoding(final String providerId) throws IOException {
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, LATIN_LOCATION), StandardCharsets.UTF_8, true));
    final Charset readOnly = Charset.forName("ISO-2022-CN");

    assertThrows(IllegalArgumentException.class, () -> playlist.setTextEncoding(readOnly));
  }

  private static String text(final String providerId, final String location) {
    switch (providerId) {
      case "pls":
        return "[playlist]\r\nFile1=" + location + "\r\nNumberOfEntries=1\r\nVersion=2\r\n";
      case "mpcpl":
        return "MPCPLAYLIST\r\n1,type,0\r\n1,filename," + location + "\r\n";
      case "plp":
        return "PLP PLAYLIST\r\nVERSION 1.20\r\n\r\nHARP, " + location + "\r\n";
      default:
        throw new IllegalArgumentException(providerId);
    }
  }

  private static byte[] bytes(final String text, final Charset charset, final boolean byteOrderMark) {
    return ((byteOrderMark ? BYTE_ORDER_MARK : "") + text).getBytes(charset);
  }

  private static AbstractTextPlaylist read(final String providerId, final byte[] content) throws IOException {
    return (AbstractTextPlaylist) SpecificPlaylistFactory.getInstance().findProviderById(providerId).readFrom(new ByteArrayInputStream(content));
  }

  private static byte[] write(final SpecificPlaylist playlist) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    playlist.writeTo(out);
    return out.toByteArray();
  }

  private static boolean startsWith(final byte[] bytes, final byte[] prefix) {
    return bytes.length >= prefix.length && Arrays.equals(Arrays.copyOf(bytes, prefix.length), prefix);
  }
}
