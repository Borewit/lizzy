/*
 * Copyright (c) 2008, Christophe Delory
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 *   * Redistributions of source code must retain the above copyright
 *     notice, this list of conditions and the following disclaimer.
 *   * Redistributions in binary form must reproduce the above copyright
 *     notice, this list of conditions and the following disclaimer in the
 *     documentation and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY CHRISTOPHE DELORY ``AS IS'' AND ANY
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL CHRISTOPHE DELORY BE LIABLE FOR ANY
 * DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package io.github.borewit.lizzy.playlist.plp;

import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.playlist.internal.PlaylistTextReader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The PLP playlist format, which lists locations of files in a standard text format.
 *
 * @author Christophe Delory
 * @version $Revision: 91 $
 * @since 0.2.0
 */
public class PLPProvider implements SpecificPlaylistProvider {
  private final Logger logger = LogManager.getLogger(PLPProvider.class);

  public static Charset TextEncoding = StandardCharsets.UTF_16LE;

  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".plp"},
        new String[]{"text/plain"}, // FIXME
        new PlayerSupport[]
          {
          },
        "Sansa Playlist File"),
    };

  @Override
  public String getId() {
    return "plp";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    // A byte order mark tells the text encoding, and is not part of the first line
    final PlaylistTextReader text = PlaylistTextReader.read(inputStream, TextEncoding); // Throws NullPointerException if in is null. May throw IOException.
    final BufferedReader reader = text.getReader();

    PLP ret = new PLP();
    ret.setProvider(this);
    if (text.getTextEncoding().canEncode()) {
      // Otherwise the playlist is written in the text encoding of the playlist format
      ret.setTextEncoding(text.getTextEncoding());
    }
    ret.setByteOrderMark(text.hasByteOrderMark());

    String line;
    boolean magic1Found = false;
    boolean magic2Found = false;
    String disk = null;

    while ((line = reader.readLine()) != null) // May throw IOException.
    {
      line = line.trim();

      if (line.length() > 0) {
        // First the PLP marker string.
        if (!magic1Found) {
          if (!"PLP PLAYLIST".equals(line))
          {
            throw new IllegalArgumentException("Not a PLP playlist format");
          }

          magic1Found = true;
          continue;
        }

        // Then the version marker string.
        if (!magic2Found) {
          if (!"VERSION 1.20".equals(line))
          {
            logger.error("Malformed PLP playlist (no version information)");
            ret = null;
            break;
          }

          magic2Found = true;
          continue;
        }

        final int idx = line.indexOf(',');

        if (idx <= 0) {
          logger.error("Malformed PLP playlist (playlist entry line format)");
          ret = null;
          break;
        }

        final String tmpDisk = line.substring(0, idx).trim(); // Shall not throw IndexOutOfBoundsException.

        if (disk == null) {
          disk = tmpDisk;
        } else if (!disk.equals(tmpDisk)) {
          logger.error("Malformed PLP playlist (inconsistent disk specifier)");
          ret = null;
          break;
        }

        ret.getFilenames().add(line.substring(idx + 1).trim()); // Shall not throw IndexOutOfBoundsException.
      }
    }

    if ((ret != null) && (disk != null)) {
      ret.setDiskSpecifier(disk);
    }

    return ret;
  }

  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) throws IOException {
    final PLP ret = new PLP();
    ret.setProvider(this);

    PlaylistFlattener.forEachContent(playlist, "PLP", content -> addToPlaylist(ret.getFilenames(), content));

    return ret;
  }

  /**
   * Adds the song file name of the specified content to the input list.
   *
   * @param filenames the resulting list of file names. Shall not be <code>null</code>.
   * @param content   the content of the entry to add. Shall not be <code>null</code>.
   */
  private void addToPlaylist(final List<String> filenames, final Content content) {
    filenames.add(content.toString()); // Shall not throw UnsupportedOperationException, ClassCastException, NullPointerException, IllegalArgumentException.
  }
}
