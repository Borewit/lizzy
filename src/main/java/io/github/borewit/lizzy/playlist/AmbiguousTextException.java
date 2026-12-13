package io.github.borewit.lizzy.playlist;

import java.nio.charset.Charset;

/**
 * Thrown when a playlist cannot be written, because what is written would be read back as other text.
 * A playlist without byte order mark does not tell its text encoding, which is detected when it is read:
 * text in windows-1252 of which the bytes are valid UTF-8 as well, is read back as UTF-8.
 */
public class AmbiguousTextException extends UnmappableTextException {
  private static final long serialVersionUID = 1L;

  private final transient Charset detectedEncoding;

  /**
   * @param text             the text which would be read back as other text.
   * @param textEncoding     the text encoding of the playlist.
   * @param detectedEncoding the text encoding the playlist would be read back in.
   */
  public AmbiguousTextException(final String text, final Charset textEncoding, final Charset detectedEncoding) {
    super(text, textEncoding);
    this.detectedEncoding = detectedEncoding;
  }

  /**
   * @return the text encoding the playlist would be read back in. <code>null</code> after deserialization.
   */
  public Charset getDetectedEncoding() {
    return detectedEncoding;
  }

  @Override
  public String getMessage() {
    return String.format("\"%s\" written as %s would be read back as %s", getText(), getTextEncoding(), detectedEncoding);
  }
}
