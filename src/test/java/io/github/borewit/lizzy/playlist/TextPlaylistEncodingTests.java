package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.mpcpl.MPCPLProvider;
import io.github.borewit.lizzy.playlist.plp.PLPProvider;
import io.github.borewit.lizzy.playlist.pls.PLSProvider;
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

  private static final String LATIN_LOCATION = "\u201Ccaf\u00E9\u201D \u2013 \u20AC.mp3";
  private static final String CYRILLIC_LOCATION = "Ж.mp3";
  private static final String BYTE_ORDER_MARK = "﻿";

  @ParameterizedTest(name = "{0} as {1}, byte order mark: {2}")
  @DisplayName("A playlist is written in the text encoding it has been read in, with its byte order mark")
  @CsvSource({
    "pls, windows-1252, false", "pls, UTF-8, false", "pls, UTF-8, true", "pls, UTF-16LE, true", "pls, UTF-16BE, true",
    "mpcpl, windows-1252, false", "mpcpl, UTF-8, false", "mpcpl, UTF-8, true", "mpcpl, UTF-16LE, true",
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
  @DisplayName("Every byte of a playlist which is not Unicode is written back as it was read, also the five bytes without character in windows-1252")
  @CsvSource({"pls", "mpcpl"})
  public void keepEveryWindows1252Byte(final String providerId) throws IOException {
    final StringBuilder location = new StringBuilder();
    for (int b = 0x80; b <= 0xFF; b++) {
      location.append((char) b);
    }
    // The characters U+0080 to U+00FF are the bytes 0x80 to 0xFF in ISO-8859-1
    final byte[] original = bytes(text(providerId, location + ".mp3"), StandardCharsets.ISO_8859_1, false);

    final AbstractTextPlaylist playlist = read(providerId, original);

    assertEquals("windows-1252", playlist.getTextEncoding().name(), "Text encoding");
    final String read = ((Media) playlist.toPlaylist().getRootSequence().getComponents().get(0)).getSource().toString();
    assertFalse(read.contains("\uFFFD"), read);
    assertTrue(read.contains("\u20AC\u0081"), read);
    // The line separator written is the one of the platform
    final byte[] locationBytes = (location + ".mp3").getBytes(StandardCharsets.ISO_8859_1);
    assertTrue(indexOf(write(playlist), locationBytes) >= 0, "Bytes of the location written");
  }

  private static int indexOf(final byte[] array, final byte[] part) {
    for (int i = 0; i + part.length <= array.length; i++) {
      if (Arrays.equals(Arrays.copyOfRange(array, i, i + part.length), part)) {
        return i;
      }
    }
    return -1;
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist which cannot be written in its text encoding is not written, and keeps its text encoding")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void refuseUnmappableText(final String providerId) throws IOException {
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, CYRILLIC_LOCATION), StandardCharsets.UTF_8, true));
    playlist.setTextEncoding(StandardCharsets.ISO_8859_1);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final UnmappableTextException exception = assertThrows(UnmappableTextException.class, () -> playlist.writeTo(out));

    assertTrue(exception.getText().contains(CYRILLIC_LOCATION), exception.getText());
    assertFalse(exception.getText().contains("\n"), "The line which cannot be encoded, not the whole playlist");
    assertEquals(StandardCharsets.ISO_8859_1, exception.getTextEncoding(), "Text encoding of the exception");
    assertEquals(StandardCharsets.ISO_8859_1, playlist.getTextEncoding(), "Text encoding of the playlist");
    assertEquals(0, out.size(), "Number of bytes written");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A new playlist which cannot be written in the text encoding of its format is not written with replacement characters")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void refuseUnmappableTextInNewPlaylist(final String providerId) throws IOException {
    final Playlist generic = new Playlist();
    generic.getRootSequence().addComponent(new Media(new Content(CYRILLIC_LOCATION)));
    final Charset previous = formatEncoding(providerId, Charset.forName("windows-1252"));
    try {
      final SpecificPlaylist playlist = SpecificPlaylistFactory.getInstance().findProviderById(providerId).toSpecificPlaylist(generic);
      final ByteArrayOutputStream out = new ByteArrayOutputStream();

      assertThrows(UnmappableTextException.class, () -> playlist.writeTo(out));

      assertEquals(0, out.size(), "Number of bytes written");
    } finally {
      formatEncoding(providerId, previous);
    }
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

    final byte[] written = write(playlist);

    final byte[] mark = BYTE_ORDER_MARK.getBytes(StandardCharsets.UTF_16BE);
    assertTrue(startsWith(written, mark), "Byte order mark written");
    assertFalse(startsWith(Arrays.copyOfRange(written, mark.length, written.length), mark), "Second byte order mark written");
    final AbstractTextPlaylist readBack = read(providerId, written);
    assertEquals(StandardCharsets.UTF_16BE, readBack.getTextEncoding(), "Text encoding read back");
    assertEquals(LATIN_LOCATION, ((Media) readBack.toPlaylist().getRootSequence().getComponents().get(0)).getSource().toString());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A text encoding which can only be used for reading is rejected")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void rejectReadOnlyTextEncoding(final String providerId) throws IOException {
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, LATIN_LOCATION), StandardCharsets.UTF_8, true));
    final Charset readOnly = Charset.forName("ISO-2022-CN");

    assertThrows(IllegalArgumentException.class, () -> playlist.setTextEncoding(readOnly));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist in windows-1252 which would be read back as UTF-8 is not written")
  @CsvSource({"pls", "mpcpl"})
  public void refuseTextWhichLooksLikeUtf8(final String providerId) throws IOException {
    // In windows-1252 these two characters are the bytes of an e with acute accent in UTF-8
    final String location = "\u00C3\u00A9.mp3";
    final AbstractTextPlaylist playlist = read(providerId, bytes(text(providerId, LATIN_LOCATION), StandardCharsets.ISO_8859_1, false));
    final Playlist generic = new Playlist();
    generic.getRootSequence().addComponent(new Media(new Content(location)));
    final AbstractTextPlaylist edited = (AbstractTextPlaylist) playlist.getProvider().toSpecificPlaylist(generic);
    edited.setTextEncoding(playlist.getTextEncoding());
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final AmbiguousTextException exception = assertThrows(AmbiguousTextException.class, () -> edited.writeTo(out));

    assertTrue(exception.getText().contains(location), exception.getText());
    assertFalse(exception.getText().contains("\n"), "The line which is read back as other text, not the whole playlist");
    assertEquals(playlist.getTextEncoding(), exception.getTextEncoding(), "Text encoding");
    assertEquals(StandardCharsets.UTF_8, exception.getDetectedEncoding(), "Text encoding it would be read back in");
    assertEquals(playlist.getTextEncoding(), edited.getTextEncoding(), "Text encoding of the playlist");
    assertEquals(0, out.size(), "Number of bytes written");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A new playlist is written as the text encoding of its format writes it, with its byte order mark")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void writeNewPlaylistWithEncoderByteOrderMark(final String providerId) throws IOException {
    final Playlist generic = new Playlist();
    generic.getRootSequence().addComponent(new Media(new Content(LATIN_LOCATION)));
    final Charset previous = formatEncoding(providerId, StandardCharsets.UTF_16);
    try {
      final byte[] written = write(SpecificPlaylistFactory.getInstance().findProviderById(providerId).toSpecificPlaylist(generic));

      assertTrue(startsWith(written, new byte[] {(byte) 0xFE, (byte) 0xFF}), "Byte order mark of the encoder");

      final AbstractTextPlaylist withoutMark = (AbstractTextPlaylist) SpecificPlaylistFactory.getInstance().findProviderById(providerId).toSpecificPlaylist(generic);
      withoutMark.setByteOrderMark(false);
      assertFalse(startsWith(write(withoutMark), new byte[] {(byte) 0xFE, (byte) 0xFF}), "Byte order mark, when asked to leave it out");
    } finally {
      formatEncoding(providerId, previous);
    }
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist can be read in a text encoding which cannot be used for writing")
  @CsvSource({"pls", "mpcpl", "plp"})
  public void readInReadOnlyTextEncoding(final String providerId) throws IOException {
    final Charset previous = formatEncoding(providerId, Charset.forName("ISO-2022-CN"));
    try {
      final AbstractTextPlaylist playlist = read(providerId, text(providerId, "song.mp3").getBytes(StandardCharsets.US_ASCII));

      assertNull(playlist.getTextEncoding(), "Text encoding");
      assertEquals(1, playlist.toPlaylist().getRootSequence().getComponentsNumber(), "Number of entries");
    } finally {
      formatEncoding(providerId, previous);
    }
  }

  @ParameterizedTest(name = "{0} as {1}")
  @DisplayName("A playlist which would not be read back in its text encoding without byte order mark, is not written")
  @CsvSource({"pls, UTF-16BE", "pls, UTF-16LE", "mpcpl, UTF-16BE"})
  public void refuseUnreadableWithoutByteOrderMark(final String providerId, final String charsetName) throws IOException {
    final Playlist generic = new Playlist();
    generic.getRootSequence().addComponent(new Media(new Content(LATIN_LOCATION)));
    final AbstractTextPlaylist playlist = (AbstractTextPlaylist) SpecificPlaylistFactory.getInstance().findProviderById(providerId).toSpecificPlaylist(generic);
    playlist.setTextEncoding(Charset.forName(charsetName));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    assertThrows(AmbiguousTextException.class, () -> playlist.writeTo(out));
    assertEquals(0, out.size(), "Number of bytes written");

    playlist.setByteOrderMark(true);
    final AbstractTextPlaylist readBack = read(providerId, write(playlist));
    assertEquals(Charset.forName(charsetName), readBack.getTextEncoding(), "Text encoding with byte order mark");
    assertEquals(LATIN_LOCATION, ((Media) readBack.toPlaylist().getRootSequence().getComponents().get(0)).getSource().toString());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A PLP playlist is written in the text encoding which has been set, as its text encoding is detected when reading")
  @CsvSource({"windows-1252", "UTF-8", "UTF-16BE"})
  public void writePlpInTextEncodingSet(final String charsetName) throws IOException {
    final Charset encoding = Charset.forName(charsetName);
    final Playlist generic = new Playlist();
    generic.getRootSequence().addComponent(new Media(new Content(LATIN_LOCATION)));
    final AbstractTextPlaylist playlist = (AbstractTextPlaylist) SpecificPlaylistFactory.getInstance().findProviderById("plp").toSpecificPlaylist(generic);
    playlist.setTextEncoding(encoding);

    final byte[] written = write(playlist);

    assertArrayEquals(bytes(text("plp", LATIN_LOCATION), encoding, false), written, "Bytes written");
    assertEquals(encoding, read("plp", written).getTextEncoding(), "Text encoding read back");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("The text encoding of a PLP playlist without byte order mark is detected, and kept on writing")
  @CsvSource({"UTF-16LE", "UTF-16BE", "UTF-8", "windows-1252"})
  public void detectTextEncodingOfPlp(final String charsetName) throws IOException {
    final Charset encoding = Charset.forName(charsetName);
    final byte[] original = bytes(text("plp", LATIN_LOCATION), encoding, false);

    final AbstractTextPlaylist playlist = read("plp", original);

    assertEquals(encoding, playlist.getTextEncoding(), "Text encoding");
    assertFalse(playlist.hasByteOrderMark(), "Byte order mark");
    assertEquals(LATIN_LOCATION, ((Media) playlist.toPlaylist().getRootSequence().getComponents().get(0)).getSource().toString());
    assertArrayEquals(original, write(playlist), "Bytes written");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("The byte order of a PLP playlist is detected with many characters of which the low byte is zero")
  @CsvSource({"UTF-16LE", "UTF-16BE"})
  public void detectByteOrderOfPlp(final String charsetName) throws IOException {
    final Charset encoding = Charset.forName(charsetName);
    final StringBuilder location = new StringBuilder();
    for (int i = 0; i < 64; i++) {
      location.append('\u4E00');
    }
    location.append(".mp3");

    final AbstractTextPlaylist playlist = read("plp", bytes(text("plp", location.toString()), encoding, false));

    assertEquals(encoding, playlist.getTextEncoding(), "Text encoding");
    assertEquals(location.toString(), ((Media) playlist.toPlaylist().getRootSequence().getComponents().get(0)).getSource().toString());
  }

  /**
   * Sets the text encoding of a playlist format, and gives the one it had.
   */
  private static Charset formatEncoding(final String providerId, final Charset encoding) {
    final Charset previous;
    switch (providerId) {
      case "pls":
        previous = PLSProvider.TextEncoding;
        PLSProvider.TextEncoding = encoding;
        return previous;
      case "mpcpl":
        previous = MPCPLProvider.TextEncoding;
        MPCPLProvider.TextEncoding = encoding;
        return previous;
      case "plp":
        previous = PLPProvider.TextEncoding;
        PLPProvider.TextEncoding = encoding;
        return previous;
      default:
        throw new IllegalArgumentException(providerId);
    }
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
