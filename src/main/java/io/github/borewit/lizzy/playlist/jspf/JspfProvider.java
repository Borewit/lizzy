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
package io.github.borewit.lizzy.playlist.jspf;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.playlist.jspf.json.JsonJspf;
import io.github.borewit.lizzy.playlist.jspf.json.JsonJspfPlaylist;
import io.github.borewit.lizzy.playlist.jspf.json.JsonJspfTrack;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * JSON XSPF Playlist implementation
 */
public class JspfProvider implements SpecificPlaylistProvider {
  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
    // To keep the numbers which are only passed on as they are
    .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".jspf"},
        new String[]{"application/jspf+json"}, // Informal MIME type
        new PlayerSupport[]
          {
            new PlayerSupport(PlayerSupport.Player.VLC_MEDIA_PLAYER, true, null),
          },
        "JSON XSPF "),
    };

  @Override
  public String getId() {
    return "jspf";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    final JsonNode document = OBJECT_MAPPER.readTree(inputStream);
    if (document == null || document.isNull() || document.isMissingNode()) {
      // The JSON literal null is not a JSPF playlist
      return null;
    }
    // Lizzy up to 4.2.0 wrote the playlist itself as the document
    final JsonNode playlist = document.has("playlist") ? document.get("playlist") : document;
    if (!playlist.isObject() || (playlist == document && !playlist.has("track") && !playlist.has("tracks"))) {
      throw new IOException("Not a JSPF playlist");
    }
    return new JspfPlaylist(this, OBJECT_MAPPER.treeToValue(playlist, JsonJspfPlaylist.class));
  }

  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) throws IOException {
    JsonJspfPlaylist jspfPlaylist = new JsonJspfPlaylist();
    PlaylistFlattener.forEachContent(playlist, "JSPF", content -> addToPlaylist(jspfPlaylist.getTracks(), content));
    return new JspfPlaylist(this, jspfPlaylist);
  }

  public void writeTo(OutputStream out, JsonJspfPlaylist playlist) throws IOException {
    OBJECT_MAPPER.writeValue(out, new JsonJspf(playlist));
  }

  /**
   * Adds one entry for the specified content to the input track list.
   *
   * @param playlistTracks the parent playlist. Shall not be <code>null</code>.
   * @param content        the content of the entry to add. Shall not be <code>null</code>.
   */
  private void addToPlaylist(List<JsonJspfTrack> playlistTracks, final Content content) {
    final JsonJspfTrack track = new JsonJspfTrack();
    track.setLocation(List.of(content.toString()));

    if (content.getDuration() > 0L) {
      track.setDuration(content.getDuration());
    }
    playlistTracks.add(track);
  }
}
