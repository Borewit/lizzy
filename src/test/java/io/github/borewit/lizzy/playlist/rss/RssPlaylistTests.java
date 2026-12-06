package io.github.borewit.lizzy.playlist.rss;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("RSS Playlist Tests")
public class RssPlaylistTests {

  @Test
  @DisplayName("An RSS playlist written by Lizzy can be read back")
  public void writeAndReadBack() throws IOException {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content("http://example.com/first.mp3")));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    new RSSProvider().toSpecificPlaylist(playlist).writeTo(out);

    assertEquals(Collections.singletonList("http://example.com/first.mp3"), read(out.toByteArray()));
  }

  @Test
  @DisplayName("An RSS document without channel is an empty playlist")
  public void readWithoutChannel() throws IOException {
    assertEquals(Collections.emptyList(), read("<rss version=\"2.0\"/>".getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  @DisplayName("A channel without items is an empty playlist")
  public void readWithoutItems() throws IOException {
    final String rss = "<rss version=\"2.0\"><channel><title>t</title><link>http://example.com</link><description>d</description></channel></rss>";

    assertEquals(Collections.emptyList(), read(rss.getBytes(StandardCharsets.UTF_8)));
  }

  private static List<String> read(final byte[] content) throws IOException {
    final Playlist playlist = new RSSProvider().readFrom(new ByteArrayInputStream(content)).toPlaylist();
    return playlist.getRootSequence().getComponents().stream()
      .map(component -> ((Media) component).getSource().toString())
      .collect(Collectors.toList());
  }
}
