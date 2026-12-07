package io.github.borewit.lizzy.playlist.internal;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.AbstractPlaylistComponent;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Parallel;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.Sequence;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Turns a generic playlist into the plain list of entries a playlist format without structure can hold.
 * Repeated sequences and media are expanded.
 * Used by the providers of the playlist formats which are a list of entries.
 */
public final class PlaylistFlattener {

  /**
   * The highest number of entries a playlist is expanded to.
   */
  public static final int MAX_ENTRIES = 1_000_000;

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
   *                                  or a sequence or media which is repeated indefinitely,
   *                                  or it expands to more than {@link #MAX_ENTRIES} entries.
   */
  public static void forEachContent(final Playlist playlist, final String formatName, final Consumer<Content> consumer) {
    forEachContent(playlist.getRootSequence(), formatName, consumer);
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
    // The sizes are counted once, a repeated sequence is visited many times
    final Map<Sequence, Double> sizes = new IdentityHashMap<>();
    if (size(component, sizes) > MAX_ENTRIES) {
      // Rejected before any entry is passed on
      throw new IllegalArgumentException(unsupported(formatName, "a playlist of more than " + MAX_ENTRIES + " entries, with its repeated media expanded"));
    }
    flatten(component, formatName, consumer, sizes);
  }

  private static void flatten(final AbstractPlaylistComponent component, final String formatName, final Consumer<Content> consumer, final Map<Sequence, Double> sizes) {
    if (component instanceof Sequence) {
      final Sequence sequence = (Sequence) component;

      if (sequence.getRepeatCount() < 0) {
        throw new IllegalArgumentException(unsupported(formatName, "a sequence repeated indefinitely"));
      }

      // A sequence without entries is visited once, to find what the format does not support
      final double repeats = sizes.getOrDefault(sequence, 0.0) == 0 ? Math.min(1, repeats(sequence)) : repeats(sequence);
      for (long iter = 0; iter < repeats; iter++) {
        sequence.getComponents().forEach(child -> flatten(child, formatName, consumer, sizes));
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
        final double repeats = repeats(media);
        for (long iter = 0; iter < repeats; iter++) {
          consumer.accept(media.getSource());
        }
      }
    }
  }

  /**
   * Gives the number of times a component is played: a fractional repeat count is rounded up.
   */
  private static double repeats(final AbstractPlaylistComponent component) {
    final double repeats = Math.ceil(component.getRepeatCount());
    // A repeat count which is not a number is taken for zero
    return Double.isNaN(repeats) ? 0 : repeats;
  }

  /**
   * Counts the entries a component expands to.
   * What cannot be expanded counts as nothing: it is reported while expanding.
   *
   * @param sizes receives the number of entries of each sequence which is played.
   */
  private static double size(final AbstractPlaylistComponent component, final Map<Sequence, Double> sizes) {
    final double repeats = repeats(component);
    if (repeats <= 0) {
      // Not played, whatever it holds
      return 0;
    }
    if (component instanceof Sequence) {
      double entries = 0;
      for (AbstractPlaylistComponent child : ((Sequence) component).getComponents()) {
        entries += size(child, sizes);
      }
      final double size = entries == 0 ? 0 : entries * repeats;
      sizes.put((Sequence) component, size);
      return size;
    }
    if (component instanceof Media) {
      return ((Media) component).getSource() == null ? 0 : repeats;
    }
    return 0;
  }

  private static String unsupported(final String formatName, final String feature) {
    return "The " + formatName + " playlist format does not support " + feature;
  }
}
