package io.github.borewit.lizzy.playlist.internal;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.AbstractPlaylistComponent;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Parallel;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.Sequence;

import java.util.function.Consumer;

/**
 * Turns a generic playlist into the plain list of entries a playlist format without structure can hold.
 * Repeated sequences and media are expanded.
 * Used by the providers of the playlist formats which are a list of entries.
 */
public final class PlaylistFlattener {

  private PlaylistFlattener() {
  }

  /**
   * Passes the content of every media of the playlist to the consumer, in the order of play.
   * The content of a repeated media, and of the media in a repeated sequence, is passed once for each time it is played.
   * A media without content is skipped.
   *
   * @param playlist   the generic playlist. Shall not be <code>null</code>.
   * @param formatName the name of the playlist format the entries are for, like <code>M3U</code>, used in error messages.
   * @param consumer   receives the content of each entry. Shall not be <code>null</code>.
   * @throws IllegalArgumentException if the playlist cannot be represented as a list of entries:
   *                                  it holds a parallel time container, a timed media,
   *                                  or a sequence or media which is repeated indefinitely.
   */
  public static void forEachContent(final Playlist playlist, final String formatName, final Consumer<Content> consumer) {
    flatten(playlist.getRootSequence(), formatName, consumer);
  }

  /**
   * Passes the content of every media of a part of a playlist to the consumer, in the order of play.
   *
   * @param component  the generic playlist component. Shall not be <code>null</code>.
   * @param formatName the name of the playlist format the entries are for, used in error messages.
   * @param consumer   receives the content of each entry. Shall not be <code>null</code>.
   * @throws IllegalArgumentException if the component cannot be represented as a list of entries.
   * @see #forEachContent(Playlist, String, Consumer)
   */
  public static void forEachContent(final AbstractPlaylistComponent component, final String formatName, final Consumer<Content> consumer) {
    flatten(component, formatName, consumer);
  }

  private static void flatten(final AbstractPlaylistComponent component, final String formatName, final Consumer<Content> consumer) {
    if (component instanceof Sequence) {
      final Sequence sequence = (Sequence) component;

      if (sequence.getRepeatCount() < 0) {
        throw new IllegalArgumentException(unsupported(formatName, "a sequence repeated indefinitely"));
      }

      // A fractional repeat count is rounded up
      for (int iter = 0; iter < sequence.getRepeatCount(); iter++) {
        sequence.getComponents().forEach(child -> flatten(child, formatName, consumer));
      }
    } else if (component instanceof Parallel) {
      throw new IllegalArgumentException(unsupported(formatName, "media played at the same time"));
    } else if (component instanceof Media) {
      final Media media = (Media) component;

      if (media.getDuration() != null) {
        throw new IllegalArgumentException(unsupported(formatName, "a timed media"));
      }

      if (media.getRepeatCount() < 0) {
        throw new IllegalArgumentException(unsupported(formatName, "a media repeated indefinitely"));
      }

      if (media.getSource() != null) {
        for (int iter = 0; iter < media.getRepeatCount(); iter++) {
          consumer.accept(media.getSource());
        }
      }
    }
  }

  private static String unsupported(final String formatName, final String feature) {
    return "The " + formatName + " playlist format does not support " + feature;
  }
}
