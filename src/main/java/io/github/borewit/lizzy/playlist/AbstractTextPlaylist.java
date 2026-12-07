package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.playlist.internal.PlaylistTextReader;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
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
   * A playlist which cannot be represented in it, is written in the text encoding of the playlist format.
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
   * Text which cannot be represented in it, or which would be read back as other text, is written in the text encoding of the playlist format.
   *
   * @param out             the stream to write to. Shall not be <code>null</code>.
   * @param text            the text of this playlist.
   * @param defaultEncoding the text encoding of the playlist format.
   * @throws IOException if any I/O error occurs.
   */
  protected void writeText(final OutputStream out, final String text, final Charset defaultEncoding) throws IOException {
    out.write(encode(text, defaultEncoding));
    out.flush();
  }

  private byte[] encode(final String text, final Charset defaultEncoding) {
    if (textEncoding == null && byteOrderMark == null) {
      // Nothing has been specified for this playlist: as the text encoding of the playlist format writes it
      return text.getBytes(defaultEncoding);
    }
    Charset encoding = withoutOwnByteOrderMark(textEncoding == null ? defaultEncoding : textEncoding);
    if (!encoding.newEncoder().canEncode(text)) {
      encoding = withoutOwnByteOrderMark(defaultEncoding);
    }
    final boolean unicode = isUnicode(encoding);
    final byte[] bytes = (hasByteOrderMark() && unicode ? BYTE_ORDER_MARK + text : text).getBytes(encoding);
    if (!unicode && StandardCharsets.UTF_8.equals(defaultEncoding) && PlaylistTextReader.isUtf8(bytes)
      && !new String(bytes, StandardCharsets.UTF_8).equals(text)) {
      // These bytes are valid UTF-8 as well, and would be read back as other text
      return (hasByteOrderMark() ? BYTE_ORDER_MARK + text : text).getBytes(StandardCharsets.UTF_8);
    }
    return bytes;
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
