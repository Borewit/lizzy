package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.content.Content;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Playlist normalization")
public class PlaylistNormalizationTests {

  @Test
  @DisplayName("Consecutive identical media are kept as they are")
  public void keepConsecutiveIdenticalMedia() {
    Playlist playlist = new Playlist();
    addMedia(playlist.getRootSequence(), "x.mp3", "a.mp3", "a.mp3", "a.mp3", "b.mp3", "b.mp3", "c.mp3");

    playlist.normalize();

    assertEquals(Arrays.asList("x.mp3", "a.mp3", "a.mp3", "a.mp3", "b.mp3", "b.mp3", "c.mp3"), play(playlist), "Media played");
    assertEquals(7, playlist.getRootSequence().getComponentsNumber(), "Number of components in the root sequence");
  }

  @Test
  @DisplayName("Normalizing twice gives the same result as normalizing once")
  public void normalizeIsIdempotent() {
    Playlist playlist = new Playlist();
    addMedia(playlist.getRootSequence(), "a.mp3", "a.mp3");
    addMedia(addSequence(playlist.getRootSequence(), 2), "b.mp3", "b.mp3", "c.mp3");

    playlist.normalize();
    final String once = toString(playlist);
    playlist.normalize();

    assertEquals(once, toString(playlist), "Playlist structure");
    assertEquals(Arrays.asList("a.mp3", "a.mp3", "b.mp3", "b.mp3", "c.mp3", "b.mp3", "b.mp3", "c.mp3"), play(playlist), "Media played");
  }

  @Test
  @DisplayName("Consecutive repeated sequences keep their order")
  public void keepOrderOfConsecutiveRepeatedSequences() {
    Playlist playlist = new Playlist();
    addMedia(addSequence(playlist.getRootSequence(), 2), "a.mp3", "b.mp3");
    addMedia(addSequence(playlist.getRootSequence(), 2), "c.mp3", "d.mp3");

    playlist.normalize();

    assertEquals(Arrays.asList("a.mp3", "b.mp3", "a.mp3", "b.mp3", "c.mp3", "d.mp3", "c.mp3", "d.mp3"), play(playlist), "Media played");
  }

  @Test
  @DisplayName("Consecutive sequences played once are merged")
  public void mergeConsecutiveSequencesPlayedOnce() {
    Playlist playlist = new Playlist();
    addMedia(addSequence(playlist.getRootSequence(), 1), "a.mp3", "b.mp3");
    addMedia(addSequence(playlist.getRootSequence(), 1), "c.mp3", "d.mp3");

    playlist.normalize();

    assertEquals(Arrays.asList("a.mp3", "b.mp3", "c.mp3", "d.mp3"), play(playlist), "Media played");
    assertEquals(4, playlist.getRootSequence().getComponentsNumber(), "Number of components in the root sequence");
  }

  @Test
  @DisplayName("A sequence holding a single media keeps its position")
  public void keepPositionOfSingleMediaSequence() {
    Playlist playlist = new Playlist();
    addMedia(playlist.getRootSequence(), "x.mp3");
    addMedia(addSequence(playlist.getRootSequence(), 2), "a.mp3");
    addMedia(playlist.getRootSequence(), "b.mp3");

    playlist.normalize();

    assertEquals(Arrays.asList("x.mp3", "a.mp3", "a.mp3", "b.mp3"), play(playlist), "Media played");
  }

  @Test
  @DisplayName("Consecutive duplicates survive a conversion via the generic playlist")
  public void convertPlaylistWithConsecutiveDuplicates(@TempDir Path tempDir) throws IOException {
    final List<String> entries = Arrays.asList("x.mp3", "a.mp3", "a.mp3", "b.mp3", "b.mp3", "b.mp3", "c.mp3");
    final Path playlistPath = tempDir.resolve("duplicates.m3u8");
    Files.write(playlistPath, entries, StandardCharsets.UTF_8);

    SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().readFrom(playlistPath);
    assertNotNull(specificPlaylist, "Playlist read");
    SpecificPlaylist converted = specificPlaylist.getProvider().toSpecificPlaylist(specificPlaylist.toPlaylist());
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    converted.writeTo(out);

    assertEquals(entries, Arrays.asList(out.toString(StandardCharsets.UTF_8.name()).split("\\R")), "Entries written");
  }

  @Test
  @DisplayName("A media repeated indefinitely in a sequence repeated indefinitely stays repeated indefinitely")
  public void keepIndefiniteRepeatCount() {
    final Playlist playlist = new Playlist();
    addMedia(playlist.getRootSequence(), "first.mp3");
    final Sequence sequence = addSequence(playlist.getRootSequence(), -1.0f);
    addMedia(sequence, "a.mp3");
    sequence.getComponents().get(0).setRepeatCount(-1.0f);

    playlist.normalize();

    final AbstractPlaylistComponent media = playlist.getRootSequence().getComponents().get(1);
    assertTrue(media instanceof Media, "The sequence is replaced by its media");
    assertTrue(media.getRepeatCount() < 0, "Repeat count " + media.getRepeatCount());
  }

  @Test
  @DisplayName("A root sequence merged with a sequence repeated indefinitely is repeated indefinitely")
  public void keepIndefiniteRepeatCountOfRootSequence() {
    for (float rootRepeatCount : new float[] {1.0f, 2.0f, -1.0f}) {
      final Playlist playlist = new Playlist();
      playlist.getRootSequence().setRepeatCount(rootRepeatCount);
      addMedia(addSequence(playlist.getRootSequence(), -1.0f), "a.mp3", "b.mp3");

      playlist.normalize();

      assertEquals(2, playlist.getRootSequence().getComponentsNumber(), "Number of root components");
      assertTrue(playlist.getRootSequence().getRepeatCount() < 0, "Repeat count " + playlist.getRootSequence().getRepeatCount());
    }
  }

  @Test
  @DisplayName("A sequence which is not played, as its repeat count is not a number, is not replaced by a media which is played")
  public void keepRepeatCountWhichIsNotNumber() {
    for (float mediaRepeatCount : new float[] {1.0f, 2.0f, -1.0f}) {
      final Playlist playlist = new Playlist();
      addMedia(playlist.getRootSequence(), "first.mp3");
      final Sequence sequence = addSequence(playlist.getRootSequence(), Float.NaN);
      addMedia(sequence, "a.mp3");
      sequence.getComponents().get(0).setRepeatCount(mediaRepeatCount);

      playlist.normalize();

      final AbstractPlaylistComponent media = playlist.getRootSequence().getComponents().get(1);
      assertTrue(media instanceof Media, "The sequence is replaced by its media");
      assertEquals(0.0f, media.getRepeatCount(), "Repeat count");
    }
  }

  private static void addMedia(final AbstractTimeContainer container, final String... sources) {
    for (String source : sources) {
      container.addComponent(new Media(new Content(source)));
    }
  }

  private static Sequence addSequence(final AbstractTimeContainer container, final float repeatCount) {
    final Sequence sequence = new Sequence();
    sequence.setRepeatCount(repeatCount);
    container.addComponent(sequence);
    return sequence;
  }

  /**
   * Lists the media sources in the order they are played, taking the repeat counts into account.
   */
  private static List<String> play(final Playlist playlist) {
    final List<String> played = new ArrayList<>();
    play(playlist.getRootSequence(), played);
    return played;
  }

  private static void play(final AbstractPlaylistComponent component, final List<String> played) {
    for (int iter = 0; iter < component.getRepeatCount(); iter++) {
      if (component instanceof Media) {
        played.add(((Media) component).getSource().toString());
      } else {
        ((AbstractTimeContainer) component).getComponents().forEach(child -> play(child, played));
      }
    }
  }

  private static String toString(final Playlist playlist) {
    final StringBuilder sb = new StringBuilder();
    toString(playlist.getRootSequence(), sb);
    return sb.toString();
  }

  private static void toString(final AbstractPlaylistComponent component, final StringBuilder sb) {
    sb.append(component.getClass().getSimpleName()).append('x').append(component.getRepeatCount());
    if (component instanceof Media) {
      sb.append(':').append(((Media) component).getSource());
    } else {
      sb.append('[');
      ((AbstractTimeContainer) component).getComponents().forEach(child -> {
        toString(child, sb);
        sb.append(' ');
      });
      sb.append(']');
    }
  }
}
