package io.github.borewit.lizzy.playlist;

import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;

/**
 * Thrown when a playlist cannot be written, because it holds text which cannot be represented in the text encoding of the playlist.
 */
public class UnmappableTextException extends CharacterCodingException {
  private static final long serialVersionUID = 1L;

  private final String text;
  private final transient Charset textEncoding;

  /**
   * @param text         the text which cannot be encoded.
   * @param textEncoding the text encoding of the playlist.
   */
  public UnmappableTextException(final String text, final Charset textEncoding) {
    super();
    this.text = text;
    this.textEncoding = textEncoding;
  }

  /**
   * @return the text which cannot be encoded.
   */
  public String getText() {
    return text;
  }

  /**
   * @return the text encoding of the playlist. <code>null</code> after deserialization.
   */
  public Charset getTextEncoding() {
    return textEncoding;
  }

  @Override
  public String getMessage() {
    return String.format("Cannot encode \"%s\" as %s", text, textEncoding);
  }
}
