package io.github.borewit.lizzy.playlist;

import org.apache.commons.io.ByteOrderMark;
import org.apache.commons.io.input.BOMInputStream;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

public abstract class AbstractPlaylistProvider implements SpecificPlaylistProvider {
  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    return this.readFrom(inputStream);
  }

  /**
   * Wraps a stream in a stream which detects a UTF-8, UTF-16 or UTF-32 byte order mark, and leaves it out.
   *
   * @param inputStream the stream to wrap.
   * @return the wrapping stream.
   * @throws UncheckedIOException if reading the first bytes of the stream fails.
   */
  public static BOMInputStream wrapInBomStream(InputStream inputStream) {
    try {
      return BOMInputStream.builder()
        .setInputStream(inputStream)
        .setByteOrderMarks(
          ByteOrderMark.UTF_8,
          ByteOrderMark.UTF_16LE,
          ByteOrderMark.UTF_16BE,
          ByteOrderMark.UTF_32LE,
          ByteOrderMark.UTF_32BE)
        .get();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

}
