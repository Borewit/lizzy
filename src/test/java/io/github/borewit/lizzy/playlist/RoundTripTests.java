package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.util.TestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Converts every sample playlist to every playlist format, writes it, and reads it back.
 */
@DisplayName("Write a playlist in every playlist format and read it back")
public class RoundTripTests {

  /**
   * The playlist formats which hold the location of a media as a URI:
   * a location which is not an absolute URI is written as a URI which depends on the working directory.
   */
  private static final Set<String> URI_FORMATS = new HashSet<>(Arrays.asList("rss", "atom"));

  /**
   * The playlist formats which hold the media of a sequence apart from its nested sequences:
   * the order of play is lost where a sequence holds both.
   */
  private static final Set<String> UNORDERED_FORMATS = new HashSet<>(Arrays.asList("smil", "wpl"));

  @TestFactory
  @DisplayName("The entries read back are the entries of the sample")
  public List<DynamicNode> roundTrip() throws IOException {
    final List<Sample> samples = readSamples();
    assertFalse(samples.isEmpty(), "Sample playlists");
    final List<SpecificPlaylistProvider> providers = SpecificPlaylistFactory.getInstance().getProviders();
    assertFalse(providers.isEmpty(), "Playlist providers");

    final List<DynamicNode> formats = new ArrayList<>();
    for (SpecificPlaylistProvider provider : providers) {
      final List<DynamicTest> tests = new ArrayList<>();
      for (Sample sample : samples) {
        tests.add(DynamicTest.dynamicTest(sample.name, () -> roundTrip(sample, provider)));
      }
      formats.add(DynamicContainer.dynamicContainer(provider.getId(), tests));
    }
    return formats;
  }

  private static void roundTrip(final Sample sample, final SpecificPlaylistProvider provider) throws IOException {
    if ("m3u".equals(provider.getId()) && !sample.entries.stream().allMatch(RoundTripTests::isLatin1)) {
      // The M3U format is written in ISO-8859-1
      assertThrows(UnmappableTextException.class, () -> write(sample.playlist, provider));
      return;
    }

    final byte[] written = write(sample.playlist, provider);
    final SpecificPlaylist readBack = provider.readFrom(new ByteArrayInputStream(written));
    assertNotNull(readBack, "Playlist read back");
    assertEquals(provider.getId(), readBack.getProvider().getId(), "Playlist format read back");
    final List<String> entries = entries(readBack.toPlaylist());

    if (UNORDERED_FORMATS.contains(provider.getId()) && sample.mixed) {
      assertEquals(sorted(sample.entries), sorted(entries), "Entries, in any order");
      return;
    }

    if (!URI_FORMATS.contains(provider.getId())) {
      assertEquals(sample.entries, entries, "Entries");
      return;
    }

    assertEquals(sample.entries.size(), entries.size(), "Number of entries");
    for (int i = 0; i < entries.size(); i++) {
      final String expected = sample.entries.get(i);
      if (isAbsoluteUri(expected)) {
        assertEquals(expected, entries.get(i), "Entry " + i);
      }
    }
  }

  private static byte[] write(final Playlist playlist, final SpecificPlaylistProvider provider) throws IOException {
    final SpecificPlaylist specificPlaylist = provider.toSpecificPlaylist(playlist);
    assertNotNull(specificPlaylist, "Specific playlist");
    assertEquals(provider.getId(), specificPlaylist.getProvider().getId(), "Playlist format");
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    specificPlaylist.writeTo(out);
    return out.toByteArray();
  }

  /**
   * Reads the sample playlists which are a list of entries: every playlist format can hold these.
   */
  private static List<Sample> readSamples() throws IOException {
    final List<Sample> samples = new ArrayList<>();
    for (Path path : TestUtil.getSamplePaths()) {
      final Playlist playlist = TestUtil.readPlaylistFrom(path);
      final List<String> entries;
      try {
        entries = entries(playlist);
      } catch (IllegalArgumentException e) {
        // Media played at the same time, timed or repeated indefinitely
        continue;
      }
      samples.add(new Sample(TestUtil.sampleFolderPath.relativize(path).toString().replace('\\', '/'), playlist, entries, isMixed(playlist.getRootSequence())));
    }
    return samples;
  }

  private static List<String> entries(final Playlist playlist) {
    final List<String> entries = new ArrayList<>();
    PlaylistFlattener.forEachContent(playlist, "test", content -> entries.add(content.toString()));
    return entries;
  }

  private static List<String> sorted(final List<String> entries) {
    final List<String> sorted = new ArrayList<>(entries);
    Collections.sort(sorted);
    return sorted;
  }

  /**
   * Tests if a sequence, or one of its nested sequences, holds both media and sequences.
   */
  private static boolean isMixed(final Sequence sequence) {
    boolean media = false;
    boolean nested = false;
    for (AbstractPlaylistComponent component : sequence.getComponents()) {
      if (component instanceof Sequence) {
        nested = true;
        if (isMixed((Sequence) component)) {
          return true;
        }
      } else {
        media = true;
      }
    }
    return media && nested;
  }

  private static boolean isLatin1(final String text) {
    return StandardCharsets.ISO_8859_1.newEncoder().canEncode(text);
  }

  private static boolean isAbsoluteUri(final String location) {
    try {
      final URI uri = new URI(location);
      // A scheme of one letter is the drive of a Windows path
      return uri.isAbsolute() && uri.getScheme().length() > 1 && !uri.isOpaque();
    } catch (URISyntaxException e) {
      return false;
    }
  }

  private static final class Sample {
    final String name;
    final Playlist playlist;
    final List<String> entries;
    final boolean mixed;

    Sample(final String name, final Playlist playlist, final List<String> entries, final boolean mixed) {
      this.name = name;
      this.playlist = playlist;
      this.entries = entries;
      this.mixed = mixed;
    }
  }
}
