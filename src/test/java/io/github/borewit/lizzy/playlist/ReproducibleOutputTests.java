package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.rss.RSSProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Reproducible output")
public class ReproducibleOutputTests {

  private static final String LOCATION = "http://example.com/a.mp3";

  /**
   * The date and time a feed was written on.
   */
  private static final Pattern TIMESTAMP = Pattern.compile("<(updated|published|pubDate|lastBuildDate)>[^<]*<");

  private static Playlist playlist() {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content(LOCATION)));
    playlist.getRootSequence().addComponent(new Media(new Content("http://example.com/b.mp3")));
    playlist.getRootSequence().addComponent(new Media(new Content(LOCATION)));
    return playlist;
  }

  private static String write(final PlaylistFormat format, final Playlist playlist) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    SpecificPlaylistFactory.getInstance().getProvider(format).toSpecificPlaylist(playlist).writeTo(out);
    return new String(out.toByteArray(), StandardCharsets.UTF_8);
  }

  @ParameterizedTest
  @DisplayName("The same playlist is written as the same text")
  @ValueSource(strings = {"atom", "plist", "rmp", "rss"})
  public void sameText(final String format) throws IOException {
    final PlaylistFormat playlistFormat = PlaylistFormat.valueOf(format);
    assertEquals(
      TIMESTAMP.matcher(write(playlistFormat, playlist())).replaceAll("<$1><"),
      TIMESTAMP.matcher(write(playlistFormat, playlist())).replaceAll("<$1><"));
  }

  @Test
  @DisplayName("Every Atom ID is different, also for a repeated location")
  public void uniqueAtomIds() throws IOException {
    final Set<String> ids = new HashSet<>();
    final Matcher id = Pattern.compile("urn:uuid:[0-9a-f-]{36}").matcher(write(PlaylistFormat.atom, playlist()));
    while (id.find()) {
      ids.add(id.group());
    }
    assertEquals(4, ids.size(), "The feed and three entries: " + ids);
  }

  @ParameterizedTest
  @DisplayName("An unknown length is not written as a negative number")
  @ValueSource(booleans = {false, true})
  public void unknownRssLength(final boolean rssMedia) throws IOException {
    final RSSProvider provider = new RSSProvider();
    provider.setUseRSSMedia(rssMedia);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    provider.toSpecificPlaylist(playlist()).writeTo(out);
    final String rss = new String(out.toByteArray(), StandardCharsets.UTF_8);

    assertFalse(rss.contains("\"-1\""), rss);
    final Playlist readBack = provider.readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist();
    assertTrue(((Media) readBack.getRootSequence().getComponents().get(0)).getSource().getLength() < 0L, "Length read back");
  }
}
