package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.playlist.xspf.XspfProvider;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Text encoding of XML playlists")
public class XmlTextEncodingTests {

  private static final String LOCATION = "café Ж.mp3";
  private static final String LATIN_LOCATION = "café.mp3";

  @ParameterizedTest(name = "{0}, byte order mark: {1}")
  @DisplayName("Read a playlist in the text encoding it declares")
  @CsvSource({
    "UTF-8, false",
    "UTF-8, true",
    "UTF-16LE, true",
    "UTF-16BE, true",
    "UTF-16LE, false",
    "UTF-16BE, false",
  })
  public void readDeclaredUnicodeEncoding(final String charsetName, final boolean byteOrderMark) throws IOException {
    final Charset charset = Charset.forName(charsetName);
    final String declared = charsetName.startsWith("UTF-16") ? "UTF-16" : charsetName;
    final String xml = (byteOrderMark ? "﻿" : "") + "<?xml version=\"1.0\" encoding=\"" + declared + "\"?>" + xspf(LOCATION);

    assertEquals(LOCATION, readLocation(new XspfProvider(), xml.getBytes(charset)));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("The declared text encoding overrules the text encoding of the provider")
  @CsvSource({"ISO-8859-1", "windows-1252", "ISO-8859-15"})
  public void readDeclaredSingleByteEncoding(final String charsetName) throws IOException {
    final String xml = "<?xml version='1.0' encoding='" + charsetName + "'?>\n" + xspf(LATIN_LOCATION);

    assertEquals(LATIN_LOCATION, readLocation(new XspfProvider(), xml.getBytes(Charset.forName(charsetName))));
  }

  @ParameterizedTest(name = "{0}, byte order mark: {2}")
  @DisplayName("A text encoding may be declared by an alias the XML parser does not know")
  @CsvSource({
    "UTF8, UTF-8, false",
    "UTF8, UTF-8, true",
    "Cp1252, windows-1252, false",
    "ISO8859_1, ISO-8859-1, false",
    "UTF16, UTF-16, true",
    "UTF16, UTF-16LE, false",
    "Cp1140, IBM01140, false",
  })
  public void readDeclaredAlias(final String alias, final String charsetName, final boolean byteOrderMark) throws IOException {
    final Charset charset = Charset.forName(charsetName);
    final String bom = byteOrderMark && charset.equals(StandardCharsets.UTF_8) ? "\uFEFF" : "";
    final String xml = bom + "<?xml version=\"1.0\" encoding=\"" + alias + "\"?>" + xspf(LATIN_LOCATION);

    assertEquals(LATIN_LOCATION, readLocation(new XspfProvider(), xml.getBytes(charset)));
  }

  @Test
  @DisplayName("A declared text encoding which is not known is reported")
  public void readUnknownDeclaredEncoding() {
    final String xml = "<?xml version=\"1.0\" encoding=\"no-such-encoding\"?>" + xspf(LATIN_LOCATION);

    assertThrows(IOException.class, () -> new XspfProvider().readFrom(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))));
  }

  @Test
  @DisplayName("A playlist with a UTF-8 byte order mark, but without declaration, is read as UTF-8")
  public void readByteOrderMarkWithoutDeclaration() throws IOException {
    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(StandardCharsets.ISO_8859_1);

    assertEquals(LOCATION, readLocation(provider, ("﻿" + xspf(LOCATION)).getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("A playlist which does not tell its text encoding is read in the text encoding of the provider")
  public void readWithProviderEncoding() throws IOException {
    assertEquals(LOCATION, readLocation(new XspfProvider(), xspf(LOCATION).getBytes(StandardCharsets.UTF_8)), "Default text encoding");

    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(StandardCharsets.ISO_8859_1);
    assertEquals(LATIN_LOCATION, readLocation(provider, xspf(LATIN_LOCATION).getBytes(StandardCharsets.ISO_8859_1)), "Without declaration");

    final String withoutEncoding = "<?xml version=\"1.0\"?>" + xspf(LATIN_LOCATION);
    assertEquals(LATIN_LOCATION, readLocation(provider, withoutEncoding.getBytes(StandardCharsets.ISO_8859_1)), "Declaration without encoding");
  }

  @Test
  @DisplayName("A playlist is written in the text encoding of the provider, and can be read back")
  public void writeWithProviderEncoding() throws IOException {
    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(StandardCharsets.ISO_8859_1);
    final SpecificPlaylist read = provider.readFrom(new ByteArrayInputStream(xspf(LATIN_LOCATION).getBytes(StandardCharsets.ISO_8859_1)));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    read.writeTo(out);

    final String written = new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
    assertTrue(written.contains("encoding=\"ISO-8859-1\""), written);
    assertTrue(written.contains(LATIN_LOCATION), written);
    assertEquals(LATIN_LOCATION, readLocation(new XspfProvider(), out.toByteArray()), "Read back by a provider with the default text encoding");
  }

  @Test
  @DisplayName("A processing instruction is not taken for the XML declaration")
  public void readWithProcessingInstruction() throws IOException {
    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(StandardCharsets.ISO_8859_1);
    final String xml = "<?xml-stylesheet href=\"encoding.xsl\"?>" + xspf(LATIN_LOCATION);

    assertEquals(LATIN_LOCATION, readLocation(provider, xml.getBytes(StandardCharsets.ISO_8859_1)));
  }

  @Test
  @DisplayName("A long declaration without encoding is read in the text encoding of the provider")
  public void readLongDeclarationWithoutEncoding() throws IOException {
    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(StandardCharsets.ISO_8859_1);
    final String padding = new String(new char[1100]).replace('\0', ' ');
    final String xml = "<?xml version=\"1.0\"" + padding + "?>" + xspf(LATIN_LOCATION);

    assertEquals(LATIN_LOCATION, readLocation(provider, xml.getBytes(StandardCharsets.ISO_8859_1)));
  }

  @ParameterizedTest(name = "{0}, byte order mark: {1}")
  @DisplayName("Read a UTF-32 playlist")
  @CsvSource({"UTF-32LE, false", "UTF-32BE, false", "UTF-32LE, true", "UTF-32BE, true"})
  public void readUtf32(final String charsetName, final boolean byteOrderMark) throws IOException {
    final String xml = (byteOrderMark ? "\uFEFF" : "") + "<?xml version=\"1.0\" encoding=\"" + (byteOrderMark ? "UTF-32" : charsetName) + "\"?>" + xspf(LOCATION);

    assertEquals(LOCATION, readLocation(new XspfProvider(), xml.getBytes(Charset.forName(charsetName))));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A UTF-16 playlist without byte order mark and without declaration is read in the text encoding of the provider")
  @CsvSource({"UTF-16LE", "UTF-16BE"})
  public void readUtf16WithProviderEncoding(final String charsetName) throws IOException {
    final Charset charset = Charset.forName(charsetName);
    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(charset);

    assertEquals(LOCATION, readLocation(provider, xspf(LOCATION).getBytes(charset)));
  }

  @Test
  @DisplayName("Read an EBCDIC playlist which declares its text encoding")
  public void readEbcdic() throws IOException {
    final String xml = "<?xml version=\"1.0\" encoding=\"IBM037\"?>" + xspf(LATIN_LOCATION);

    assertEquals(LATIN_LOCATION, readLocation(new XspfProvider(), xml.getBytes(Charset.forName("IBM037"))));
  }

  @Test
  @DisplayName("An EBCDIC playlist which does not declare its text encoding is read in the text encoding of the provider")
  public void readEbcdicWithProviderEncoding() throws IOException {
    final Charset charset = Charset.forName("IBM500");
    final XspfProvider provider = new XspfProvider();
    provider.setTextEncoding(charset);
    final String xml = "<?xml version=\"1.0\"?>" + xspf("track!.mp3");

    assertEquals("track!.mp3", readLocation(provider, xml.getBytes(charset)));
  }

  @Test
  @DisplayName("Reading starts when the XML declaration is complete, without waiting for more of the stream")
  public void doNotWaitForMoreBytes() throws IOException {
    final byte[] declaration = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?>".getBytes(StandardCharsets.ISO_8859_1);
    final int[] position = {0};
    final InputStream waiting = new InputStream() {
      @Override
      public int read() {
        if (position[0] >= declaration.length) {
          throw new IllegalStateException("Read past the XML declaration");
        }
        return declaration[position[0]++];
      }

      @Override
      public int read(final byte[] b, final int off, final int len) {
        if (position[0] >= declaration.length) {
          throw new IllegalStateException("Read past the XML declaration");
        }
        final int count = Math.min(len, declaration.length - position[0]);
        System.arraycopy(declaration, position[0], b, off, count);
        position[0] += count;
        return count;
      }
    };

    assertEquals(declaration.length, JaxbPlaylistProvider.peek(new java.io.BufferedInputStream(waiting, 16)).length);
  }

  @Test
  @DisplayName("Looking for the declaration leaves the stream where it was")
  public void tellsTextEncoding() throws IOException {
    final byte[] declared = "<?xml version=\"1.0\" encoding=\"ISO-8859-1\"?><a/>".getBytes(StandardCharsets.ISO_8859_1);
    final InputStream in = new ByteArrayInputStream(declared);
    assertTrue(JaxbPlaylistProvider.tellsTextEncoding(in));
    assertEquals(declared.length, in.available(), "Bytes left to read");

    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml version=\"1.0\"?><a encoding=\"x\"/>")), "Attribute named encoding");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<a/>")), "No declaration");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml-stylesheet href=\"encoding.xsl\" encoding=\"x\"?><a/>")), "Processing instruction");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml version=\"1.0\" standalone=\"encoding\"?><a/>")), "Value named encoding");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml version=\"1.0\"")), "Unfinished declaration");
    assertTrue(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml\tversion=\"1.0\"\n encoding = \"UTF-8\"?><a/>")), "White space in the declaration");
    final String padding = new String(new char[2000]).replace('\0', ' ');
    assertTrue(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml version=\"1.0\"" + padding + "encoding=\"UTF-8\"?><a/>")), "Long declaration");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<?xml version=\"1.0\"" + padding + "?><a encoding=\"x\"/>")), "Long declaration without encoding");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("")), "Empty");
    assertFalse(JaxbPlaylistProvider.tellsTextEncoding(stream("<")), "One byte");
  }

  private static InputStream stream(final String text) {
    return new ByteArrayInputStream(text.getBytes(StandardCharsets.ISO_8859_1));
  }

  private static String xspf(final String location) {
    return "<playlist version=\"1\" xmlns=\"http://xspf.org/ns/0/\"><trackList><track><location>" + location + "</location></track></trackList></playlist>";
  }

  private static String readLocation(final XspfProvider provider, final byte[] content) throws IOException {
    final SpecificPlaylist specificPlaylist = provider.readFrom(new ByteArrayInputStream(content));
    assertNotNull(specificPlaylist, "Playlist read");
    final Media media = (Media) specificPlaylist.toPlaylist().getRootSequence().getComponents().get(0);
    return media.getSource().toString();
  }
}
