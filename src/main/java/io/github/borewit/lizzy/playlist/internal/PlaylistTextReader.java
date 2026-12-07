package io.github.borewit.lizzy.playlist.internal;

import io.github.borewit.lizzy.playlist.AbstractPlaylistProvider;
import org.apache.commons.io.input.BOMInputStream;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;

/**
 * Opens the text of a playlist in a text based format.
 */
public final class PlaylistTextReader {

  private PlaylistTextReader() {
  }

  /**
   * Opens a reader for the text of a playlist.
   * A byte order mark at the start tells the text encoding, and is left out of the text.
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
    final Charset encoding = bomInputStream.hasBOM() ? Charset.forName(bomInputStream.getBOM().getCharsetName()) : defaultEncoding;
    return new BufferedReader(new InputStreamReader(bomInputStream, encoding));
  }
}
