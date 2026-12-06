package io.github.borewit.lizzy.playlist.rmp;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("RMP Playlist Tests")
public class RmpPlaylistTests {

  @Test
  @DisplayName("An RMP playlist written by Lizzy can be read back")
  public void writeAndReadBack() throws IOException {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content("http://example.com/first.mp3")));
    playlist.getRootSequence().addComponent(new Media(new Content("second.mp3")));
    final RmpProvider provider = new RmpProvider();
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    provider.toSpecificPlaylist(playlist).writeTo(out);

    assertEquals(Arrays.asList("http://example.com/first.mp3", "second.mp3"), read(out.toByteArray()));
  }

  @Test
  @DisplayName("Without server, the file name of a track is its location")
  public void readWithoutServer() throws IOException {
    final String rmp = "<PACKAGE><TRACKLIST><TRACK><TRACKID>1</TRACKID><FILENAME>song.mp3</FILENAME></TRACK></TRACKLIST></PACKAGE>";

    assertEquals(Collections.singletonList("song.mp3"), read(rmp.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("Without location of the server, the file name of a track is its location")
  public void readWithServerWithoutLocation() throws IOException {
    final String rmp = "<PACKAGE><SERVER><NETNAME>example.com</NETNAME></SERVER>"
      + "<TRACKLIST><TRACK><TRACKID>1</TRACKID><FILENAME>song.mp3</FILENAME></TRACK></TRACKLIST></PACKAGE>";

    assertEquals(Collections.singletonList("song.mp3"), read(rmp.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("The location of the server is applied to each track")
  public void readWithServer() throws IOException {
    final String rmp = "<PACKAGE><TARGET>7</TARGET><SERVER><NETNAME>example.com</NETNAME><LOCATION>/%pid/%lid/%fid/%f</LOCATION></SERVER>"
      + "<TRACKLIST><LISTID>3</LISTID><TRACK><TRACKID>1</TRACKID><FILENAME>song.mp3</FILENAME></TRACK></TRACKLIST></PACKAGE>";

    assertEquals(Collections.singletonList("http://example.com/7/3/1/song.mp3"), read(rmp.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("A package without track list is an empty playlist")
  public void readWithoutTrackList() throws IOException {
    assertEquals(Collections.emptyList(), read("<PACKAGE><TITLE>Empty</TITLE></PACKAGE>".getBytes(StandardCharsets.UTF_8)));
  }

  private static List<String> read(final byte[] content) throws IOException {
    final Playlist playlist = new RmpProvider().readFrom(new ByteArrayInputStream(content)).toPlaylist();
    return playlist.getRootSequence().getComponents().stream()
      .map(component -> ((Media) component).getSource().toString())
      .collect(Collectors.toList());
  }
}
