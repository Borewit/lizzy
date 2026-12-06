package io.github.borewit.lizzy.playlist.internal;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Parallel;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.Sequence;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Flatten a generic playlist to a list of entries")
public class PlaylistFlattenerTests {

  @Test
  @DisplayName("Entries are passed in the order of play")
  public void keepOrder() {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(media("a", 1f));
    final Sequence nested = new Sequence();
    nested.addComponent(media("b", 1f));
    nested.addComponent(media("c", 1f));
    playlist.getRootSequence().addComponent(nested);
    playlist.getRootSequence().addComponent(media("d", 1f));

    assertEquals(Arrays.asList("a", "b", "c", "d"), flatten(playlist));
  }

  @Test
  @DisplayName("Repeated media and sequences are expanded")
  public void expandRepeats() {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(media("a", 2f));
    final Sequence nested = new Sequence();
    nested.setRepeatCount(2f);
    nested.addComponent(media("b", 1f));
    nested.addComponent(media("c", 2f));
    playlist.getRootSequence().addComponent(nested);

    assertEquals(Arrays.asList("a", "a", "b", "c", "c", "b", "c", "c"), flatten(playlist));
  }

  @Test
  @DisplayName("A fractional repeat count is rounded up, a repeat count of zero gives no entries")
  public void fractionalAndZeroRepeats() {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(media("a", 1.5f));
    playlist.getRootSequence().addComponent(media("b", 0f));
    final Sequence nested = new Sequence();
    nested.setRepeatCount(0f);
    nested.addComponent(media("c", 1f));
    playlist.getRootSequence().addComponent(nested);

    assertEquals(Arrays.asList("a", "a"), flatten(playlist));
  }

  @Test
  @DisplayName("A media without content is skipped")
  public void skipMediaWithoutContent() {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media());
    playlist.getRootSequence().addComponent(media("a", 1f));

    assertEquals(Collections.singletonList("a"), flatten(playlist));
  }

  @Test
  @DisplayName("A playlist which is not a list of entries is rejected, naming the playlist format")
  public void rejectUnsupported() {
    final Playlist withParallel = new Playlist();
    withParallel.getRootSequence().addComponent(new Parallel());
    assertEquals("The TEST playlist format does not support media played at the same time", failure(withParallel));

    final Playlist withTimedMedia = new Playlist();
    final Media timed = media("a", 1f);
    timed.setDuration(1000L);
    withTimedMedia.getRootSequence().addComponent(timed);
    assertEquals("The TEST playlist format does not support a timed media", failure(withTimedMedia));

    final Playlist withEndlessMedia = new Playlist();
    withEndlessMedia.getRootSequence().addComponent(media("a", -1f));
    assertEquals("The TEST playlist format does not support a media repeated indefinitely", failure(withEndlessMedia));

    final Playlist withEndlessSequence = new Playlist();
    final Sequence endless = new Sequence();
    endless.setRepeatCount(-1f);
    endless.addComponent(media("a", 1f));
    withEndlessSequence.getRootSequence().addComponent(endless);
    assertEquals("The TEST playlist format does not support a sequence repeated indefinitely", failure(withEndlessSequence));
  }

  @Test
  @DisplayName("A part of a playlist can be flattened")
  public void flattenComponent() {
    final Sequence sequence = new Sequence();
    sequence.setRepeatCount(2f);
    sequence.addComponent(media("a", 1f));
    final List<String> entries = new ArrayList<>();

    PlaylistFlattener.forEachContent(sequence, "TEST", content -> entries.add(content.toString()));

    assertEquals(Arrays.asList("a", "a"), entries);
  }

  private static List<String> flatten(final Playlist playlist) {
    final List<String> entries = new ArrayList<>();
    PlaylistFlattener.forEachContent(playlist, "TEST", content -> entries.add(content.toString()));
    return entries;
  }

  private static String failure(final Playlist playlist) {
    return assertThrows(IllegalArgumentException.class, () -> flatten(playlist)).getMessage();
  }

  private static Media media(final String location, final float repeatCount) {
    final Media media = new Media();
    media.setSource(new Content(location));
    media.setRepeatCount(repeatCount);
    return media;
  }
}
