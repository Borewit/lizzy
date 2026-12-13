package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.playlist.internal.PlaylistTextReader;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * A playlist in a text based format, which is written in the text encoding it has been read in.
 */
public abstract class AbstractTextPlaylist implements SpecificPlaylist {

  private static final char BYTE_ORDER_MARK = '\uFEFF';

  /**
   * The text encoding of this playlist, <code>null</code> for the text encoding of the playlist format.
   */
  private Charset textEncoding = null;

  /**
   * Whether this playlist is written with a byte order mark, <code>null</code> if that has not been specified.
   */
  private Boolean byteOrderMark = null;

  /**
   * Returns the text encoding of this playlist.
   * A playlist which has been read, has the text encoding it has been read in.
   *
   * @return a text encoding, <code>null</code> if the text encoding of the playlist format is used.
   * @see #setTextEncoding
   */
  public Charset getTextEncoding() {
    return textEncoding;
  }

  /**
   * Specifies the text encoding this playlist is written in.
   * A playlist which cannot be represented in it, or which would be read back as other text without a byte order mark,
   * is not written: the text encoding is never changed to make the playlist fit.
   *
   * @param textEncoding a text encoding, <code>null</code> to use the text encoding of the playlist format.
   * @throws IllegalArgumentException if the text encoding can only be used for reading, like <code>ISO-2022-CN</code>.
   * @see #getTextEncoding
   */
  public void setTextEncoding(final Charset textEncoding) {
    if (textEncoding != null && !textEncoding.canEncode()) {
      throw new IllegalArgumentException("Text encoding " + textEncoding.name() + " cannot be used for writing");
    }
    this.textEncoding = textEncoding;
  }

  /**
   * Specifies if this playlist is written with a byte order mark.
   * Defaults to <code>false</code>, a playlist which has been read with a byte order mark, keeps it.
   *
   * @return <code>true</code> if the playlist is written with a byte order mark.
   * @see #setByteOrderMark
   */
  public boolean hasByteOrderMark() {
    return Boolean.TRUE.equals(byteOrderMark);
  }

  /**
   * Specifies if this playlist is written with a byte order mark.
   * Only applies to the Unicode text encodings.
   *
   * @param byteOrderMark <code>true</code> to write the playlist with a byte order mark.
   * @see #hasByteOrderMark
   */
  public void setByteOrderMark(final boolean byteOrderMark) {
    this.byteOrderMark = byteOrderMark;
  }

  /**
   * Writes the text of this playlist, in its text encoding.
   * The text encoding is never changed to make the text fit: nothing is written if the text cannot be encoded.
   *
   * @param out             the stream to write to. Shall not be <code>null</code>.
   * @param text            the text of this playlist.
   * @param defaultEncoding the text encoding of the playlist format.
   * @throws UnmappableTextException if a line cannot be represented in the text encoding of this playlist.
   * @throws AmbiguousTextException  if the text would be read back as other text, because the playlist has no byte order mark
   *                                 and its bytes are valid in the text encoding which is detected when reading.
   * @throws IOException             if any I/O error occurs.
   */
  protected void writeText(final OutputStream out, final String text, final Charset defaultEncoding) throws IOException {
    final byte[] bytes = encode(text, defaultEncoding);
    out.write(bytes);
    out.flush();
  }

  private byte[] encode(final String text, final Charset defaultEncoding) throws UnmappableTextException {
    if (textEncoding == null && byteOrderMark == null) {
      // Nothing has been specified for this playlist: as the text encoding of the playlist format writes it
      checkEncodable(text, withoutOwnByteOrderMark(defaultEncoding));
      final byte[] bytes = text.getBytes(defaultEncoding);
      if (withoutOwnByteOrderMark(defaultEncoding).equals(defaultEncoding)) {
        // No byte order mark has been written by the encoder
        checkReadBack(bytes, text, defaultEncoding, defaultEncoding);
      }
      return bytes;
    }
    final Charset encoding = withoutOwnByteOrderMark(textEncoding == null ? defaultEncoding : textEncoding);
    checkEncodable(text, encoding);
    final boolean mark = hasByteOrderMark() && isUnicode(encoding);
    final byte[] bytes = (mark ? BYTE_ORDER_MARK + text : text).getBytes(encoding);
    if (!mark) {
      checkReadBack(bytes, text, encoding, defaultEncoding);
    }
    return bytes;
  }

  private static void checkEncodable(final String text, final Charset encoding) throws UnmappableTextException {
    if (!encoding.canEncode()) {
      throw new UnmappableTextException(text, encoding);
    }
    final CharsetEncoder encoder = encoding.newEncoder();
    if (!encoder.canEncode(text)) {
      throw new UnmappableTextException(firstLineWhichCannotBeEncoded(text, encoder), encoding);
    }
  }

  /**
   * Checks that the bytes of this playlist are read back as the same text.
   * Without byte order mark the text encoding is not known when reading.
   */
  private static void checkReadBack(final byte[] bytes, final String text, final Charset encoding, final Charset defaultEncoding) throws AmbiguousTextException {
    final Charset detected = PlaylistTextReader.detectTextEncoding(bytes, defaultEncoding);
    if (!new String(bytes, detected).equals(text)) {
      // The line which is read back as other text, the complete text if each line on its own is read back
      String ambiguous = text;
      for (final String line : text.split("\\R")) {
        if (!new String(line.getBytes(encoding), detected).equals(line)) {
          ambiguous = line;
          break;
        }
      }
      throw new AmbiguousTextException(ambiguous, encoding, detected);
    }
  }

  /**
   * @return the first line of the text which the encoder cannot encode, the complete text if every line can be encoded.
   */
  private static String firstLineWhichCannotBeEncoded(final String text, final CharsetEncoder encoder) {
    for (final String line : text.split("\\R")) {
      if (!encoder.canEncode(line)) {
        return line;
      }
    }
    return text;
  }

  private static boolean isUnicode(final Charset encoding) {
    return encoding.name().toUpperCase(Locale.ROOT).contains("UTF-");
  }

  /**
   * Some Unicode encoders write a byte order mark themselves.
   * These are replaced with the encoding which writes the same bytes without it,
   * so the byte order mark is only written when asked for, and only once.
   */
  private static Charset withoutOwnByteOrderMark(final Charset encoding) {
    switch (encoding.name().toUpperCase(Locale.ROOT)) {
      case "UTF-16":
        return StandardCharsets.UTF_16BE;
      case "X-UTF-16LE-BOM":
        return StandardCharsets.UTF_16LE;
      case "X-UTF-32BE-BOM":
        return Charset.forName("UTF-32BE");
      case "X-UTF-32LE-BOM":
        return Charset.forName("UTF-32LE");
      default:
        return encoding;
    }
  }
}
