package io.github.borewit.lizzy.playlist.jspf.json;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The JSON document of a JSPF playlist, with the playlist as its only property.
 */
public class JsonJspf {
  @JsonProperty("playlist")
  private final JsonJspfPlaylist playlist;

  public JsonJspf(final JsonJspfPlaylist playlist) {
    this.playlist = playlist;
  }

  public JsonJspfPlaylist getPlaylist() {
    return playlist;
  }
}
