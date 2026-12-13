package io.github.borewit.lizzy.playlist.asx;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.SpecificPlaylist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Duration of an ASX entry")
public class AsxDurationTests {

  @ParameterizedTest(name = "{0}")
  @DisplayName("Read a time value")
  @CsvSource({
    "00:03:25, 205000",
    "00:03:25.5, 205500",
    "01:00:00.25, 3600250",
    "3:25, 205000",
    "25, 25000",
    "25.1234, 25123",
    "' 00:00:30 ', 30000",
    "100:00:00, 360000000"})
  public void parse(final String value, final long millis) {
    assertEquals(millis, AsxDuration.parse(value));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A value which is not a time value gives no duration")
  @ValueSource(strings = {"", "abc", "1:2:3:4", "-00:00:30", "00:03:", ":30", "1e3", "00:03:25,5"})
  public void parseInvalid(final String value) {
    assertNull(AsxDuration.parse(value));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("Write a time value")
  @CsvSource({"0, 00:00:00", "205000, 00:03:25", "205500, 00:03:25.500", "3600250, 01:00:00.250", "360000000, 100:00:00"})
  public void format(final long millis, final String value) {
    assertEquals(value, AsxDuration.format(millis));
    assertEquals(millis, AsxDuration.parse(value));
  }

  @Test
  @DisplayName("The duration of an entry is read")
  public void readDuration() throws IOException {
    final String asx = "<ASX VERSION=\"3.0\">"
      + "<ENTRY><REF HREF=\"http://example.com/a.mp3\"/><DURATION VALUE=\"00:03:25.5\"/></ENTRY>"
      + "<entry><ref href=\"http://example.com/b.mp3\"/><duration value=\"nonsense\"/></entry>"
      + "<ENTRY><REF HREF=\"http://example.com/c.mp3\"/></ENTRY>"
      + "</ASX>";

    final Playlist playlist = new AsxProvider().readFrom(new ByteArrayInputStream(asx.getBytes(StandardCharsets.US_ASCII))).toPlaylist();

    assertEquals(3, playlist.getRootSequence().getComponentsNumber(), "Number of entries");
    assertEquals(205500L, media(playlist, 0).getDuration(), "Duration");
    assertNull(media(playlist, 1).getDuration(), "Duration which is not a time value");
    assertNull(media(playlist, 2).getDuration(), "Duration which is not given");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("An entry with a duration of zero is read without duration")
  @ValueSource(strings = {"00:00:00", "0.0001"})
  public void readZeroDuration(final String value) throws IOException {
    final String asx = "<ASX VERSION=\"3.0\"><ENTRY><REF HREF=\"http://example.com/a.mp3\"/><DURATION VALUE=\"" + value + "\"/></ENTRY></ASX>";

    final Playlist playlist = new AsxProvider().readFrom(new ByteArrayInputStream(asx.getBytes(StandardCharsets.US_ASCII))).toPlaylist();

    assertEquals(1, playlist.getRootSequence().getComponentsNumber(), "Number of entries");
    assertNull(media(playlist, 0).getDuration(), "Duration");
  }

  @Test
  @DisplayName("The duration of an entry is written, and read back")
  public void writeDuration() throws IOException {
    final Playlist playlist = new Playlist();
    final Media timed = new Media(new Content("http://example.com/a.mp3"));
    timed.setDuration(205500L);
    playlist.getRootSequence().addComponent(timed);
    playlist.getRootSequence().addComponent(new Media(new Content("http://example.com/b.mp3")));
    final AsxProvider provider = new AsxProvider();
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final SpecificPlaylist asx = provider.toSpecificPlaylist(playlist);
    asx.writeTo(out);

    final String written = new String(out.toByteArray(), StandardCharsets.US_ASCII);
    assertTrue(written.contains("<DURATION VALUE=\"00:03:25.500\"/>"), written);
    assertEquals(1, written.split("<DURATION", -1).length - 1, "Number of durations written");
    final Playlist readBack = provider.readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist();
    assertEquals(205500L, media(readBack, 0).getDuration(), "Duration read back");
    assertNull(media(readBack, 1).getDuration(), "Duration which was not given");
  }

  private static Media media(final Playlist playlist, final int index) {
    return (Media) playlist.getRootSequence().getComponents().get(index);
  }
}
