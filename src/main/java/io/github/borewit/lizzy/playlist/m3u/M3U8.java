package io.github.borewit.lizzy.playlist.m3u;


import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;

import static io.github.borewit.lizzy.playlist.m3u.M3U8Provider.M3u8TextEncoding;

/**
 * An M3U8 playlist, which is always written as UTF-8 without byte order mark.
 */
public class M3U8 extends AbstractM3U {
  /**
   * Writes this playlist as UTF-8 without byte order mark, whatever text encoding it has been read in.
   * After writing, this playlist has that text encoding and no byte order mark, if writing fails it keeps what it had.
   *
   * @param out the output stream to write to.
   * @throws IOException if any I/O error occurs.
   */
  @Override
  public void writeTo(final OutputStream out) throws IOException {
    final Charset textEncoding = getTextEncoding();
    final boolean byteOrderMark = hasByteOrderMark();
    setTextEncoding(M3u8TextEncoding);
    setByteOrderMark(false);
    boolean written = false;
    try {
      super.writeTo(out, M3u8TextEncoding);
      written = true;
    } finally {
      if (!written) {
        // A playlist which is not written keeps what it had
        setTextEncoding(textEncoding);
        setByteOrderMark(byteOrderMark);
      }
    }
  }

}
