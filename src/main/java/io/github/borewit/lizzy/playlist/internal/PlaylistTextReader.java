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

  private PlaylistTextReader() {
  }

  /**
   * Opens a reader for the text of a playlist.
   * A byte order mark at the start tells the text encoding, and is left out of the text.
   * A playlist without byte order mark is read in the default text encoding.
   * If that is UTF-8, and the playlist is not valid UTF-8, it is read as ISO-8859-1.
   *
   * @param inputStream     the playlist. Shall not be <code>null</code>.
   * @param defaultEncoding the text encoding of a playlist without byte order mark. Shall not be <code>null</code>.
   * @return a reader of the text, without byte order mark.
   * @throws IOException if reading the first bytes of the playlist fails.
   */
  public static BufferedReader open(final InputStream inputStream, final Charset defaultEncoding) throws IOException {
    final BOMInputStream bomInputStream;
    try {
      bomInputStream = AbstractPlaylistProvider.wrapInBomStream(inputStream);
    } catch (UncheckedIOException e) {
      // Reading the first bytes of the playlist failed
      throw e.getCause();
    }
    if (bomInputStream.hasBOM()) {
      return new BufferedReader(new InputStreamReader(bomInputStream, Charset.forName(bomInputStream.getBOM().getCharsetName())));
    }
    if (!StandardCharsets.UTF_8.equals(defaultEncoding)) {
      return new BufferedReader(new InputStreamReader(bomInputStream, defaultEncoding));
    }
    // Reading text which is not UTF-8 as UTF-8 would replace every non-ASCII character
    final byte[] content = bomInputStream.readAllBytes();
    return new BufferedReader(new StringReader(new String(content, isUtf8(content) ? StandardCharsets.UTF_8 : NOT_UTF8_ENCODING)));
  }

  /**
   * Tests if the given content is valid UTF-8.
   * Text in a single byte encoding, like ISO-8859-1, with non-ASCII characters is almost never valid UTF-8.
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
