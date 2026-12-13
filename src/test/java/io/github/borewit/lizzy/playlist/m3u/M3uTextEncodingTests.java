package io.github.borewit.lizzy.playlist.m3u;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.AmbiguousTextException;
import io.github.borewit.lizzy.playlist.UnmappableTextException;
import io.github.borewit.lizzy.util.TestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("M3U text encoding")
@SuppressWarnings("deprecation")
public class M3uTextEncodingTests {

  private static final String latin1Path = "C:\\Music\\Björk\\Jóga.mp3";
  private static final String cyrillicPath = "C:\\Music\\Кино\\Группа крови.mp3";
  private static final Charset windows1252 = Charset.forName("windows-1252");
  private static final String windows1252Path = "C:\\Music\\\u201CEuro\u201D \u2013 \u20AC.mp3";
  private static final byte[] utf8Bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

  @Test
  @DisplayName("Read .m3u encoded as UTF-8 without BOM")
  public void readUtf8WithoutBom() throws IOException {
    final M3U m3u = read(new M3UProvider(), bytes(StandardCharsets.UTF_8, latin1Path, cyrillicPath));

    assertEquals(Arrays.asList(latin1Path, cyrillicPath), locations(m3u), "Locations");
    assertEquals(StandardCharsets.UTF_8, m3u.getTextEncoding(), "Text encoding");
    assertFalse(m3u.hasByteOrderMark(), "Byte order mark");
  }

  @Test
  @DisplayName("Read .m3u encoded as ISO-8859-1 as windows-1252")
  public void readIso88591() throws IOException {
    final M3U m3u = read(new M3UProvider(), bytes(StandardCharsets.ISO_8859_1, latin1Path));

    assertEquals(Arrays.asList(latin1Path), locations(m3u), "Locations");
    assertEquals(windows1252, m3u.getTextEncoding(), "Text encoding");
  }

  @Test
  @DisplayName("Read .m3u encoded as windows-1252, with the characters of the bytes 0x80 to 0x9F, and write it as it was read")
  public void readWindows1252() throws IOException {
    final byte[] content = bytes(windows1252, windows1252Path);
    final M3U m3u = read(new M3UProvider(), content);

    assertEquals(Arrays.asList(windows1252Path), locations(m3u), "Locations");
    assertEquals(windows1252, m3u.getTextEncoding(), "Text encoding");
    assertArrayEquals(content, write(m3u), "Content written");
  }

  @Test
  @DisplayName("Read .m3u with ASCII characters only as windows-1252")
  public void readAscii() throws IOException {
    final M3U m3u = read(new M3UProvider(), bytes(StandardCharsets.US_ASCII, "C:\\Music\\song.mp3"));

    assertEquals(windows1252, m3u.getTextEncoding(), "Text encoding");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist is written in the text encoding it has been read with")
  @CsvSource({
    "m3u/playlist-iso-8859-1.m3u, windows-1252, false",
    "m3u/playlist-utf8-bom.m3u, UTF-8, true",
    "m3u/playlist-utf16le-bom.m3u, UTF-16LE, true",
    "m3u/playlist-utf16be-bom.m3u, UTF-16BE, true",
  })
  public void keepTextEncoding(final String sample, final String charsetName, final boolean byteOrderMark) throws IOException {
    final Charset charset = Charset.forName(charsetName);
    final M3U m3u = read(new M3UProvider(), Files.readAllBytes(TestUtil.sampleFolderPath.resolve(sample)));
    final List<String> expectedLocations = Arrays.asList("C:\\Music\\SampleMusic.mp3", M3uPlaylistTests.m3uSpecialCharPath);

    assertEquals(charset, m3u.getTextEncoding(), "Text encoding read");
    assertEquals(byteOrderMark, m3u.hasByteOrderMark(), "Byte order mark read");
    assertEquals(expectedLocations, locations(m3u), "Locations read");

    final byte[] written = write(m3u);

    String text = new String(written, charset);
    assertEquals(byteOrderMark, text.startsWith("\uFEFF"), "Byte order mark written");
    if (byteOrderMark) {
      text = text.substring(1);
    }
    final List<String> expectedLines = Arrays.asList(
      "#EXTM3U",
      "#EXTINF:111,Sample artist name - Sample track title",
      expectedLocations.get(0),
      "#EXTINF:222,Special characters",
      expectedLocations.get(1));
    assertEquals(expectedLines, Arrays.asList(text.split("\\R")), "Lines written");
  }

  @Test
  @DisplayName("Read and write .m3u8 as UTF-8 without BOM")
  public void keepM3u8WithoutBom() throws IOException {
    final byte[] content = bytes(StandardCharsets.UTF_8, latin1Path, cyrillicPath);
    final M3U8Provider provider = new M3U8Provider();
    final M3U8 m3u8;
    try (InputStream in = new ByteArrayInputStream(content)) {
      m3u8 = (M3U8) provider.readFrom(in);
    }

    assertFalse(m3u8.hasByteOrderMark(), "Byte order mark");
    assertArrayEquals(content, write(m3u8), "Content written");
  }

  @Test
  @DisplayName("Read .m3u8 which is not valid UTF-8 as windows-1252, and write it as UTF-8")
  public void readM3u8WhichIsNotUtf8() throws IOException {
    final M3U8 m3u8;
    try (InputStream in = new ByteArrayInputStream(bytes(windows1252, latin1Path, windows1252Path))) {
      m3u8 = (M3U8) new M3U8Provider().readFrom(in);
    }

    assertEquals(Arrays.asList(latin1Path, windows1252Path), locations(m3u8), "Locations");
    assertEquals(windows1252, m3u8.getTextEncoding(), "Text encoding");
    assertArrayEquals(bytes(StandardCharsets.UTF_8, latin1Path, windows1252Path), write(m3u8), "Content written");
    assertEquals(StandardCharsets.UTF_8, m3u8.getTextEncoding(), "Text encoding after writing");
  }

  @Test
  @DisplayName("An entry which windows-1252 cannot represent can be added to a .m3u8 read as windows-1252")
  public void addToM3u8WhichIsNotUtf8() throws IOException {
    final M3U8 m3u8;
    try (InputStream in = new ByteArrayInputStream(bytes(windows1252, latin1Path))) {
      m3u8 = (M3U8) new M3U8Provider().readFrom(in);
    }
    m3u8.getResources().add(resource(cyrillicPath));

    assertArrayEquals(bytes(StandardCharsets.UTF_8, latin1Path, cyrillicPath), write(m3u8), "Content written");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A .m3u8 is written as UTF-8 without byte order mark, whatever has been read or set")
  @CsvSource({"UTF-8", "UTF-16LE", "windows-1252"})
  public void writeM3u8AsUtf8(final String charsetName) throws IOException {
    final Charset charset = Charset.forName(charsetName);
    final M3U8 m3u8;
    try (InputStream in = new ByteArrayInputStream(((charsetName.startsWith("UTF") ? "\uFEFF" : "") + latin1Path + System.lineSeparator()).getBytes(charset))) {
      m3u8 = (M3U8) new M3U8Provider().readFrom(in);
    }
    m3u8.setTextEncoding(charset);
    m3u8.setByteOrderMark(true);

    assertArrayEquals(bytes(StandardCharsets.UTF_8, latin1Path), write(m3u8), "Content written");
    assertFalse(m3u8.hasByteOrderMark(), "Byte order mark after writing");
  }

  @Test
  @DisplayName("Text in windows-1252 which would be read back as UTF-8 is not written to a .m3u")
  public void refuseTextWhichLooksLikeUtf8() throws IOException {
    // In windows-1252 these two characters are the bytes of an e with acute accent in UTF-8
    final String ambiguous = "C:\\Music\\\u00C3\u00A9.mp3";
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist("C:\\Music\\song.mp3", ambiguous));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final AmbiguousTextException exception = assertThrows(AmbiguousTextException.class, () -> m3u.writeTo(out));

    assertEquals(ambiguous, exception.getText(), "Text which would be read back as other text");
    assertEquals(windows1252, exception.getTextEncoding(), "Text encoding");
    assertEquals(StandardCharsets.UTF_8, exception.getDetectedEncoding(), "Text encoding it would be read back in");
    assertEquals(0, out.size(), "Number of bytes written");

    // Next to text which is not valid UTF-8 it is read back as it is
    final M3U mixed = (M3U) new M3UProvider().toSpecificPlaylist(playlist(latin1Path, ambiguous));
    assertEquals(Arrays.asList(latin1Path, ambiguous), locations(read(new M3UProvider(), write(mixed))), "Locations read back");
  }

  @Test
  @DisplayName("A .m3u8 which is not written keeps its text encoding and its byte order mark")
  public void keepM3u8SettingsWhenWritingFails() throws IOException {
    final M3U8 m3u8;
    try (InputStream in = new ByteArrayInputStream(("\uFEFF" + latin1Path + System.lineSeparator()).getBytes(StandardCharsets.UTF_16LE))) {
      m3u8 = (M3U8) new M3U8Provider().readFrom(in);
    }
    m3u8.getResources().add(resource("C:\\Music\\\uD83D.mp3"));

    assertThrows(UnmappableTextException.class, () -> write(m3u8));

    assertEquals(StandardCharsets.UTF_16LE, m3u8.getTextEncoding(), "Text encoding after the refusal");
    assertTrue(m3u8.hasByteOrderMark(), "Byte order mark after the refusal");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A first location which starts with the bytes of a byte order mark is not written without byte order mark")
  @CsvSource({"m3u8, \uFEFFsong.mp3", "m3u, \u00FF\u00FEsong.mp3"})
  public void refuseLocationWhichStartsWithByteOrderMark(final String providerId, final String location) throws IOException {
    final AbstractM3UProvider provider = "m3u".equals(providerId) ? new M3UProvider() : new M3U8Provider();
    final AbstractM3U m3u = (AbstractM3U) provider.toSpecificPlaylist(playlist(location));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final AmbiguousTextException exception = assertThrows(AmbiguousTextException.class, () -> m3u.writeTo(out));

    assertEquals(location, exception.getText(), "Text which would be read back as other text");
    assertEquals(0, out.size(), "Number of bytes written");

    // Behind the header the same location is read back as it is
    m3u.setExtensionM3U(true);
    final AbstractM3U readBack;
    try (InputStream in = new ByteArrayInputStream(write(m3u))) {
      readBack = (AbstractM3U) provider.readFrom(in);
    }
    assertEquals(Arrays.asList(location), locations(readBack), "Locations read back");
  }

  @Test
  @DisplayName("A .m3u read in a text encoding which cannot be identified is written back byte for byte")
  public void keepUnidentifiedTextEncoding() throws IOException {
    final byte[] content = bytes(Charset.forName("windows-1251"), cyrillicPath);
    final M3U m3u = read(new M3UProvider(), content);

    assertArrayEquals(content, write(m3u), "Content written");

    // An entry which does not fit is refused, and the text encoding of the playlist is not changed
    m3u.getResources().add(resource("C:\\Music\\\u65E5\u672C.mp3"));
    assertThrows(UnmappableTextException.class, () -> write(m3u));
    assertEquals(windows1252, m3u.getTextEncoding(), "Text encoding after the refusal");
    assertFalse(m3u.hasByteOrderMark(), "Byte order mark after the refusal");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("Every byte of a playlist which is not Unicode is read without replacement character and written back, also the five bytes without character in windows-1252")
  @CsvSource({"m3u", "m3u8"})
  public void keepEveryWindows1252Byte(final String providerId) throws IOException {
    final byte[] content = withEveryHighByte();
    final AbstractM3UProvider provider = "m3u".equals(providerId) ? new M3UProvider() : new M3U8Provider();
    final AbstractM3U m3u;
    try (InputStream in = new ByteArrayInputStream(content)) {
      m3u = (AbstractM3U) provider.readFrom(in);
    }

    assertEquals("windows-1252", m3u.getTextEncoding().name(), "Text encoding");
    final String location = m3u.getResources().get(0).getLocation();
    assertEquals('\u0081', location.charAt(location.indexOf('\u20AC') + 1), "Byte 0x81");
    assertFalse(location.contains("\uFFFD"), "Replacement character");
    if ("m3u".equals(providerId)) {
      assertArrayEquals(content, write(m3u), "Content written");
    } else {
      // A .m3u8 is always written as UTF-8
      assertArrayEquals((location + System.lineSeparator()).getBytes(StandardCharsets.UTF_8), write(m3u), "Content written");
    }
  }

  /**
   * @return a playlist of one location, with every byte from 0x80 to 0xFF, which is not valid UTF-8.
   */
  static byte[] withEveryHighByte() {
    final byte[] prefix = "C:\\Music\\".getBytes(StandardCharsets.US_ASCII);
    final byte[] suffix = (".mp3" + System.lineSeparator()).getBytes(StandardCharsets.US_ASCII);
    final byte[] content = new byte[prefix.length + 128 + suffix.length];
    System.arraycopy(prefix, 0, content, 0, prefix.length);
    for (int b = 0x80; b <= 0xFF; b++) {
      content[prefix.length + b - 0x80] = (byte) b;
    }
    System.arraycopy(suffix, 0, content, prefix.length + 128, suffix.length);
    return content;
  }

  @Test
  @DisplayName("Read .m3u8 with ASCII characters only as UTF-8")
  public void readAsciiM3u8() throws IOException {
    final M3U8 m3u8;
    try (InputStream in = new ByteArrayInputStream(bytes(StandardCharsets.US_ASCII, "C:\\Music\\song.mp3"))) {
      m3u8 = (M3U8) new M3U8Provider().readFrom(in);
    }

    assertEquals(StandardCharsets.UTF_8, m3u8.getTextEncoding(), "Text encoding");
  }

  @Test
  @DisplayName("Write a new .m3u as windows-1252")
  public void writeNewPlaylistAsWindows1252() throws IOException {
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(latin1Path, windows1252Path));

    assertArrayEquals(bytes(windows1252, latin1Path, windows1252Path), write(m3u), "Content written");
  }

  @Test
  @DisplayName("Writing a .m3u fails if an entry cannot be encoded")
  public void failOnUnmappableCharacter() throws IOException {
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(latin1Path, cyrillicPath));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final UnmappableTextException exception = assertThrows(UnmappableTextException.class, () -> m3u.writeTo(out));

    assertEquals(cyrillicPath, exception.getText(), "Text which cannot be encoded");
    assertEquals(windows1252, exception.getTextEncoding(), "Text encoding");
    assertEquals(0, out.size(), "Number of bytes written");
  }

  @Test
  @DisplayName("Write a .m3u as UTF-8 with BOM if an entry cannot be encoded and the UTF-8 fallback is enabled")
  public void fallbackToUtf8() throws IOException {
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(latin1Path, cyrillicPath));
    m3u.setUtf8Fallback(true);

    final byte[] written = write(m3u);

    assertArrayEquals(utf8Bom, Arrays.copyOf(written, 3), "Byte order mark");
    assertEquals(StandardCharsets.UTF_8, m3u.getTextEncoding(), "Text encoding after writing");
    assertTrue(m3u.hasByteOrderMark(), "Byte order mark after writing");
    assertEquals(Arrays.asList(latin1Path, cyrillicPath), locations(read(new M3UProvider(), written)), "Locations read back");
  }

  @Test
  @DisplayName("The UTF-8 fallback is not used if every entry can be encoded")
  public void noFallbackWhenNotNeeded() throws IOException {
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(latin1Path));
    m3u.setUtf8Fallback(true);

    assertArrayEquals(bytes(StandardCharsets.ISO_8859_1, latin1Path), write(m3u), "Content written");
  }

  @ParameterizedTest(name = "{0}, byte order mark: {2}")
  @DisplayName("A text encoding which writes a byte order mark itself, is written with at most one byte order mark")
  @CsvSource({
    "UTF-16, UTF-16BE, true",
    "UTF-16, UTF-16BE, false",
    "x-UTF-16LE-BOM, UTF-16LE, true",
    "x-UTF-16LE-BOM, UTF-16LE, false",
    "X-UTF-32BE-BOM, UTF-32BE, true",
    "X-UTF-32BE-BOM, UTF-32BE, false",
    "X-UTF-32LE-BOM, UTF-32LE, true",
    "X-UTF-32LE-BOM, UTF-32LE, false",
  })
  public void writeSingleByteOrderMark(final String charsetName, final String expectedCharsetName, final boolean byteOrderMark) throws IOException {
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(cyrillicPath));
    m3u.setTextEncoding(Charset.forName(charsetName));
    m3u.setByteOrderMark(byteOrderMark);

    if (!byteOrderMark) {
      // Without byte order mark it would not be read back as UTF-16 or UTF-32
      assertThrows(AmbiguousTextException.class, () -> write(m3u));
      return;
    }
    final String expected = "\uFEFF" + cyrillicPath + System.lineSeparator();
    assertArrayEquals(expected.getBytes(Charset.forName(expectedCharsetName)), write(m3u), "Content written");
  }

  @ParameterizedTest(name = "UTF-8 fallback: {0}")
  @DisplayName("Writing fails on an unpaired surrogate, which no text encoding can represent")
  @CsvSource({"ISO-8859-1, false", "ISO-8859-1, true", "UTF-8, false", "UTF-16LE, false"})
  public void failOnUnpairedSurrogate(final String charsetName, final boolean utf8Fallback) throws IOException {
    final String unpairedSurrogate = "song\uD800.mp3";
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(unpairedSurrogate));
    m3u.setTextEncoding(Charset.forName(charsetName));
    m3u.setUtf8Fallback(utf8Fallback);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final UnmappableTextException exception = assertThrows(UnmappableTextException.class, () -> m3u.writeTo(out));

    assertEquals(unpairedSurrogate, exception.getText(), "Text which cannot be encoded");
    assertEquals(0, out.size(), "Number of bytes written");
  }

  @Test
  @DisplayName("Characters outside the basic multilingual plane are written as UTF-8")
  public void writeSurrogatePair() throws IOException {
    final String emojiPath = "C:\\Music\\\uD83C\uDFB5.mp3";
    final M3U8 m3u8 = (M3U8) new M3U8Provider().toSpecificPlaylist(playlist(emojiPath));

    assertArrayEquals(bytes(StandardCharsets.UTF_8, emojiPath), write(m3u8), "Content written");
  }

  @ParameterizedTest(name = "Extension M3U: {0}")
  @DisplayName("A resource without location is not written")
  @CsvSource({"false", "true"})
  public void skipResourceWithoutLocation(final boolean extensionM3U) throws IOException {
    final M3U8 m3u8 = (M3U8) new M3U8Provider().toSpecificPlaylist(playlist("first.mp3", "second.mp3"));
    final Resource withoutLocation = new Resource();
    withoutLocation.setName(cyrillicPath);
    m3u8.getResources().add(1, withoutLocation);
    m3u8.setExtensionM3U(extensionM3U);

    final String written = new String(write(m3u8), StandardCharsets.UTF_8);

    final List<String> entries = Arrays.stream(written.split("\\R")).filter(line -> !line.startsWith("#")).collect(Collectors.toList());
    assertEquals(Arrays.asList("first.mp3", "second.mp3"), entries, "Entries written");
    assertFalse(written.contains("null"), written);
    assertFalse(written.contains(cyrillicPath), written);
  }

  @ParameterizedTest(name = "UTF-8 fallback: {0}")
  @DisplayName("A text encoding which cannot represent the line separator is not written with replacement characters")
  @CsvSource({"false", "true"})
  public void failOnUnmappableSyntax(final boolean utf8Fallback) throws IOException {
    final Charset jis = Charset.forName("x-JIS0208");
    final String location = "\u30C6\u30B9\u30C8";
    assertTrue(jis.newEncoder().canEncode(location), "Location can be encoded");
    final M3U m3u = (M3U) new M3UProvider().toSpecificPlaylist(playlist(location));
    m3u.setTextEncoding(jis);
    m3u.setUtf8Fallback(utf8Fallback);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    if (utf8Fallback) {
      m3u.writeTo(out);
      assertArrayEquals(bytes(StandardCharsets.UTF_8, "\uFEFF" + location), out.toByteArray(), "Content written");
    } else {
      assertThrows(UnmappableTextException.class, () -> m3u.writeTo(out));
      assertEquals(0, out.size(), "Number of bytes written");
    }
  }

  @Test
  @DisplayName("A text encoding which can only be used for reading is rejected")
  public void rejectTextEncodingWhichCannotEncode() {
    final Charset decodeOnly = Charset.forName("ISO-2022-CN");
    assertFalse(decodeOnly.canEncode(), "Text encoding can encode");
    final M3U m3u = new M3U();
    m3u.setTextEncoding(StandardCharsets.UTF_16LE);

    assertThrows(IllegalArgumentException.class, () -> m3u.setTextEncoding(decodeOnly));

    assertEquals(StandardCharsets.UTF_16LE, m3u.getTextEncoding(), "Text encoding");
    m3u.setTextEncoding(null);
    assertNull(m3u.getTextEncoding(), "Text encoding");
  }

  @Test
  @DisplayName("A failure reading the first bytes of a playlist is an IOException")
  public void failToReadFirstBytes() {
    final IOException failure = new IOException("Cannot read");
    final InputStream failing = new InputStream() {
      @Override
      public int read() throws IOException {
        throw failure;
      }
    };

    assertSame(failure, assertThrows(IOException.class, () -> new M3UProvider().readFrom(failing)));
  }

  private static M3U read(final M3UProvider provider, final byte[] content) throws IOException {
    try (InputStream in = new ByteArrayInputStream(content)) {
      return (M3U) provider.readFrom(in);
    }
  }

  private static byte[] write(final AbstractM3U m3u) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    m3u.writeTo(out);
    return out.toByteArray();
  }

  private static byte[] bytes(final Charset charset, final String... lines) {
    final StringBuilder sb = new StringBuilder();
    for (String line : lines) {
      sb.append(line).append(System.lineSeparator());
    }
    return sb.toString().getBytes(charset);
  }

  private static Resource resource(final String location) {
    final Resource resource = new Resource();
    resource.setLocation(location);
    return resource;
  }

  private static Playlist playlist(final String... sources) {
    final Playlist playlist = new Playlist();
    for (String source : sources) {
      playlist.getRootSequence().addComponent(new Media(new Content(source)));
    }
    return playlist;
  }

  private static List<String> locations(final AbstractM3U m3u) {
    return m3u.getResources().stream().map(Resource::getLocation).collect(Collectors.toList());
  }
}
