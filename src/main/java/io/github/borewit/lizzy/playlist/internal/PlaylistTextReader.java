package io.github.borewit.lizzy.playlist.internal;

import io.github.borewit.lizzy.playlist.AbstractPlaylistProvider;
import org.apache.commons.io.input.BOMInputStream;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Opens the text of a playlist in a text based format.
 */
public final class PlaylistTextReader {

  /**
   * The text encoding of a playlist which has no byte order mark, and is not valid UTF-8.
   */
  private static final Charset NOT_UTF8_ENCODING = StandardCharsets.ISO_8859_1;

  private final BufferedReader reader;

  private final Charset textEncoding;

  private final boolean byteOrderMark;

  private PlaylistTextReader(final BufferedReader reader, final Charset textEncoding, final boolean byteOrderMark) {
    this.reader = reader;
    this.textEncoding = textEncoding;
    this.byteOrderMark = byteOrderMark;
  }

  /**
   * Opens a reader for the text of a playlist.
   *
   * @param inputStream     the playlist. Shall not be <code>null</code>.
   * @param defaultEncoding the text encoding of a playlist without byte order mark. Shall not be <code>null</code>.
   * @return a reader of the text, without byte order mark.
   * @throws IOException if reading the first bytes of the playlist fails.
   * @see #read(InputStream, Charset)
   */
  public static BufferedReader open(final InputStream inputStream, final Charset defaultEncoding) throws IOException {
    return read(inputStream, defaultEncoding).getReader();
  }

  /**
   * Opens the text of a playlist.
   * A byte order mark at the start tells the text encoding, and is left out of the text.
   * A playlist without byte order mark is read in the default text encoding.
   * If that is UTF-8, and the playlist is not valid UTF-8, it is read as ISO-8859-1.
   * If that is UTF-16, the text encoding is detected, see {@link #detectTextEncoding(byte[], Charset)}.
   *
   * @param inputStream     the playlist. Shall not be <code>null</code>.
   * @param defaultEncoding the text encoding of a playlist without byte order mark. Shall not be <code>null</code>.
   * @return the text of the playlist, with the text encoding it is read in.
   * @throws IOException if reading the first bytes of the playlist fails.
   */
  public static PlaylistTextReader read(final InputStream inputStream, final Charset defaultEncoding) throws IOException {
    final BOMInputStream bomInputStream;
    try {
      bomInputStream = AbstractPlaylistProvider.wrapInBomStream(inputStream);
    } catch (UncheckedIOException e) {
      // Reading the first bytes of the playlist failed
      throw e.getCause();
    }
    if (bomInputStream.hasBOM()) {
      final Charset encoding = Charset.forName(bomInputStream.getBOM().getCharsetName());
      return new PlaylistTextReader(new BufferedReader(new InputStreamReader(bomInputStream, encoding)), encoding, true);
    }
    if (!StandardCharsets.UTF_8.equals(defaultEncoding) && !isUtf16(defaultEncoding)) {
      return new PlaylistTextReader(new BufferedReader(new InputStreamReader(bomInputStream, defaultEncoding)), defaultEncoding, false);
    }
    final byte[] content = bomInputStream.readAllBytes();
    final Charset encoding = detectTextEncoding(content, defaultEncoding);
    return new PlaylistTextReader(new BufferedReader(new StringReader(new String(content, encoding))), encoding, false);
  }

  /**
   * Gives the text encoding a playlist without byte order mark is read in.
   * <ul>
   * <li>UTF-8 by default: UTF-8, but ISO-8859-1 if the playlist is not valid UTF-8.
   * Reading text which is not UTF-8 as UTF-8 would replace every non-ASCII character.</li>
   * <li>UTF-16 by default: UTF-16 in the byte order which the zero bytes of its ASCII characters tell.
   * A playlist without any zero byte is not UTF-16, and is read as UTF-8, or as ISO-8859-1 if it is not valid UTF-8.</li>
   * <li>Otherwise the default text encoding.</li>
   * </ul>
   *
   * @param content         the bytes of the playlist, without byte order mark.
   * @param defaultEncoding the text encoding of a playlist without byte order mark. Shall not be <code>null</code>.
   * @return the text encoding to read the playlist in.
   */
  public static Charset detectTextEncoding(final byte[] content, final Charset defaultEncoding) {
    if (isUtf16(defaultEncoding)) {
      int evenZeros = 0;
      int oddZeros = 0;
      for (int i = 0; i < content.length; i++) {
        if (content[i] == 0) {
          if ((i & 1) == 0) {
            evenZeros++;
          } else {
            oddZeros++;
          }
        }
      }
      if (evenZeros == 0 && oddZeros == 0) {
        // Text of this kind of playlist has ASCII characters, which have a zero byte in UTF-16
        return content.length == 0 ? defaultEncoding : isUtf8(content) ? StandardCharsets.UTF_8 : NOT_UTF8_ENCODING;
      }
      if (evenZeros == oddZeros) {
        return defaultEncoding;
      }
      // The high byte of an ASCII character is zero: it comes last in little-endian byte order
      return oddZeros > evenZeros ? StandardCharsets.UTF_16LE : StandardCharsets.UTF_16BE;
    }
    if (!StandardCharsets.UTF_8.equals(defaultEncoding) || isUtf8(content)) {
      return defaultEncoding;
    }
    return NOT_UTF8_ENCODING;
  }

  private static boolean isUtf16(final Charset encoding) {
    return StandardCharsets.UTF_16LE.equals(encoding) || StandardCharsets.UTF_16BE.equals(encoding) || StandardCharsets.UTF_16.equals(encoding);
  }

  /**
   * @return a reader of the text, without byte order mark.
   */
  public BufferedReader getReader() {
    return reader;
  }

  /**
   * @return the text encoding the playlist is read in.
   */
  public Charset getTextEncoding() {
    return textEncoding;
  }

  /**
   * @return <code>true</code> if the playlist starts with a byte order mark.
   */
  public boolean hasByteOrderMark() {
    return byteOrderMark;
  }

  /**
   * Tests if the given content is valid UTF-8.
   * Text in a single byte encoding, like ISO-8859-1, with non-ASCII characters is almost never valid UTF-8.
   *
   * @param content the bytes of a text.
   * @return <code>true</code> if the content is read as UTF-8.
   */
  private static boolean isUtf8(final byte[] content) {
    try {
      StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(content));
      return true;
    } catch (CharacterCodingException e) {
      return false;
    }
  }
}
