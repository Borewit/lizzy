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
package io.github.borewit.lizzy.playlist.mpcpl;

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
import java.util.Locale;

/**
 * The Media Player Classic Playlist (MPCPL) provider.
 *
 * @author Christophe Delory
 * @version $Revision: 91 $
 * @since 0.3.0
 */
public class MPCPLProvider implements SpecificPlaylistProvider {

  /**
   * The highest entry index accepted: an index creates the entries before it.
   */
  static final int MAX_ENTRIES = 1_000_000;
  private final Logger logger = LogManager.getLogger(MPCPLProvider.class);

  public static Charset TextEncoding = StandardCharsets.UTF_8;

  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".mpcpl"},
        new String[]{"text/plain"}, // FIXME
        new PlayerSupport[]
          {
            new PlayerSupport(PlayerSupport.Player.MEDIA_PLAYER_CLASSIC, true, null),
          },
        "Media Player Classic Playlist"),
    };

  @Override
  public String getId() {
    return "mpcpl";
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

    MPCPL ret = new MPCPL();
    ret.setProvider(this);
    if (text.getTextEncoding().canEncode()) {
      // Otherwise the playlist is written in the text encoding of the playlist format
      ret.setTextEncoding(text.getTextEncoding());
    }
    ret.setByteOrderMark(text.hasByteOrderMark());

    String line;
    boolean magicFound = false;

    while ((line = reader.readLine()) != null) // May throw IOException.
    {
      line = line.trim();

      if (line.length() > 0) {
        // First the MPCPL marker string.
        if (!magicFound) {
          if (!line.equalsIgnoreCase("MPCPLAYLIST"))
          {
            throw new IllegalArgumentException("Not a MPCPL playlist format");
          }

          magicFound = true;
          continue;
        }

        int idx = line.indexOf(',');

        if (idx <= 0) {
          logger.error("Malformed MPCPL playlist entry " + line);
          ret = null;
          break;
        }

        final String resourceIndexString = line.substring(0, idx).trim(); // Shall not throw IndexOutOfBoundsException.
        line = line.substring(idx + 1); // Shall not throw IndexOutOfBoundsException.

        idx = line.indexOf(',');

        if (idx <= 0) {
          logger.error("Malformed MPCPL playlist entry " + line);
          ret = null;
          break;
        }

        final String key = line.substring(0, idx).trim().toLowerCase(Locale.ROOT); // Shall not throw IndexOutOfBoundsException.
        final String value = line.substring(idx + 1).trim(); // Shall not throw IndexOutOfBoundsException.

        final int entryIndex;

        try {
          entryIndex = Integer.parseInt(resourceIndexString); // May throw NumberFormatException.
        } catch (NumberFormatException e) {
          logger.error("Invalid MPCPL entry index: " + resourceIndexString);
          ret = null;
          break;
        }

        // The first entry has index 1
        if (entryIndex < 1 || entryIndex > MAX_ENTRIES) {
          logger.error("MPCPL entry index out of range: " + entryIndex);
          ret = null;
          break;
        }

        // Ensure that the resource list has enough slots.
        while (ret.getResources().size() < entryIndex) {
          ret.getResources().add(new Resource()); // NOPMD Avoid instantiating new objects inside loops
        }

        final Resource resource = ret.getResources().get(entryIndex - 1);

        if ("filename".equals(key)) {
          resource.setFilename(value);
        } else if ("type".equals(key)) {
          resource.setType(value);
        } else if ("subtitle".equals(key)) {
          resource.setSubtitle(value);
        } else {
          logger.warn("Unknown MPCPL keyword " + key);
        }
      }
    }

    return ret;
  }

  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) throws IOException {
    final MPCPL ret = new MPCPL();
    ret.setProvider(this);

    PlaylistFlattener.forEachContent(playlist, "MPCPL", content -> addToPlaylist(ret.getResources(), content));

    return ret;
  }

  /**
   * Adds one resource for the specified content to the input list.
   *
   * @param resources the resulting list of resources. Shall not be <code>null</code>.
   * @param content   the content of the entry to add. Shall not be <code>null</code>.
   */
  private void addToPlaylist(final List<Resource> resources, final Content content) {
    final Resource resource = new Resource();
    resource.setFilename(content.toString());
    resources.add(resource); // Shall not throw UnsupportedOperationException, ClassCastException, NullPointerException, IllegalArgumentException.
  }
}
