package io.github.borewit.lizzy.playlist.atom;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Atom Playlist Tests")
public class AtomPlaylistTests {

  private static final long LAST_MODIFIED = Instant.parse("2020-02-29T12:34:56Z").toEpochMilli();

  @Test
  @DisplayName("The feed and its entries are written with their dates")
  public void writeDates() throws IOException {
    final Instant before = Instant.now().minusSeconds(1);
    final String written = write();
    final Instant after = Instant.now().plusSeconds(1);

    final List<String> updated = values(written, "updated");
    final List<String> published = values(written, "published");
    assertEquals(3, updated.size(), written);
    assertEquals(2, published.size(), written);

    // The feed, and the entry without date of last modification, are updated now
    for (String date : new String[] {updated.get(0), updated.get(2), published.get(0), published.get(1)}) {
      final Instant instant = OffsetDateTime.parse(date).toInstant();
      assertFalse(instant.isBefore(before) || instant.isAfter(after), date);
    }
    // The first entry is updated when its content was last modified
    assertEquals(Instant.ofEpochMilli(LAST_MODIFIED), OffsetDateTime.parse(updated.get(1)).toInstant());
    assertTrue(updated.get(1).startsWith("2020-02-29T12:34:56"), updated.get(1));
    assertTrue(updated.get(1).endsWith("Z"), updated.get(1));
  }

  @Test
  @DisplayName("An Atom playlist written by Lizzy can be read back")
  public void writeAndReadBack() throws IOException {
    final byte[] written = write().getBytes(StandardCharsets.UTF_8);

    final Playlist playlist = new AtomProvider().readFrom(new ByteArrayInputStream(written)).toPlaylist();

    assertNotNull(playlist);
    final List<String> sources = new ArrayList<>();
    playlist.getRootSequence().getComponents().forEach(component -> sources.add(((Media) component).getSource().toString()));
    assertEquals(List.of("http://example.com/first.mp3", "http://example.com/second.mp3"), sources);
  }

  private static String write() throws IOException {
    final Playlist playlist = new Playlist();
    final Content first = new Content("http://example.com/first.mp3");
    first.setLastModified(LAST_MODIFIED);
    playlist.getRootSequence().addComponent(new Media(first));
    playlist.getRootSequence().addComponent(new Media(new Content("http://example.com/second.mp3")));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    new AtomProvider().toSpecificPlaylist(playlist).writeTo(out);
    return new String(out.toByteArray(), StandardCharsets.UTF_8);
  }

  private static List<String> values(final String xml, final String element) {
    final List<String> values = new ArrayList<>();
    final Matcher matcher = Pattern.compile("<(?:\\w+:)?" + element + "(?:\\s[^>]*)?>([^<]*)</").matcher(xml);
    while (matcher.find()) {
      values.add(matcher.group(1));
    }
    return values;
  }
}
