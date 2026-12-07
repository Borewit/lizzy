package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.playlist.jspf.JspfProvider;
import io.github.borewit.lizzy.test.json.playlist.JsonEntry;
import io.github.borewit.lizzy.test.json.playlist.JsonPlaylist;
import io.github.borewit.lizzy.util.TestUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SpecificPlaylistFactory Tests")
public class SpecificPlaylistFactoryTests {
  @Test
  public void testLoadPlaylistProviders() {
    SpecificPlaylistFactory specificPlaylistFactory = SpecificPlaylistFactory.getInstance();
    // If this tests fails, ensure resources/META-INF.services/* are included as resources
    assertFalse(specificPlaylistFactory.getProviders().isEmpty(), "Factory should have providers loaded");
  }

  @Test
  @DisplayName("An M3U playlist in ISO-8859-1 is read with its characters when the playlist format is found by trying the providers")
  void readLatin1M3uByTryingProviders(@TempDir Path folder) throws IOException {
    // No file extension of a playlist format: every provider is tried
    final Path file = folder.resolve("playlist.txt");
    Files.write(file, "#EXTM3U\ncaf\u00e9.mp3\n".getBytes(StandardCharsets.ISO_8859_1));

    final SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().readFrom(file.toFile());

    assertNotNull(specificPlaylist, "Playlist read");
    final Media media = (Media) specificPlaylist.toPlaylist().getRootSequence().getComponents().get(0);
    assertEquals("caf\u00e9.mp3", media.getSource().toString(), "Location");
  }

  @Test
  @DisplayName("A JSPF playlist is read as JSPF when the playlist format is found by trying the providers")
  void readJspfByTryingProviders(@TempDir Path folder) throws IOException {
    // No file extension of a playlist format: every provider is tried
    final Path file = folder.resolve("playlist.txt");
    Files.copy(TestUtil.sampleFolderPath.resolve("jspf").resolve("playlist.jspf"), file);

    final SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().readFrom(file.toFile());

    assertNotNull(specificPlaylist, "Playlist read");
    assertEquals("jspf", specificPlaylist.getProvider().getId(), "Playlist format");
    final Media media = (Media) specificPlaylist.toPlaylist().getRootSequence().getComponents().get(0);
    assertEquals("http://example.com/track1", media.getSource().toString(), "Location");
  }

  @Test
  @DisplayName("The JSON literal null is not read as a JSPF playlist")
  void doNotReadJsonNullAsJspf(@TempDir Path folder) throws IOException {
    assertNull(new JspfProvider().readFrom(new ByteArrayInputStream("null".getBytes(StandardCharsets.UTF_8))), "JSPF playlist");

    final Path file = folder.resolve("playlist.txt");
    Files.write(file, "null".getBytes(StandardCharsets.UTF_8));

    final SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().readFrom(file.toFile());

    assertNotNull(specificPlaylist, "Playlist read");
    assertEquals("m3u8", specificPlaylist.getProvider().getId(), "Playlist format");
  }

  @Test
  @DisplayName("An M3U8 playlist is not read as JSPF when the playlist format is found by trying the providers")
  void readM3u8ByTryingProviders(@TempDir Path folder) throws IOException {
    final Path file = folder.resolve("playlist.txt");
    Files.write(file, "#EXTM3U\n\u0416.mp3\n".getBytes(StandardCharsets.UTF_8));

    final SpecificPlaylist specificPlaylist = SpecificPlaylistFactory.getInstance().readFrom(file.toFile());

    assertNotNull(specificPlaylist, "Playlist read");
    assertEquals("m3u8", specificPlaylist.getProvider().getId(), "Playlist format");
    final Media media = (Media) specificPlaylist.toPlaylist().getRootSequence().getComponents().get(0);
    assertEquals("\u0416.mp3", media.getSource().toString(), "Location");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist which is not in the format of its file extension is reported as an IOException")
  @ValueSource(strings = {"playlist.pls", "playlist.mpcpl", "playlist.plp", "playlist.pla", "playlist.m3u", "playlist.xspf", "playlist.jspf"})
  void reportWrongFormat(final String fileName, @TempDir Path folder) throws IOException {
    final Path file = folder.resolve(fileName);
    Files.write(file, "<not a=\"playlist\">".getBytes(StandardCharsets.UTF_8));

    final IOException exception = assertThrows(IOException.class, () -> SpecificPlaylistFactory.getInstance().readFrom(file));

    assertTrue(exception.getMessage().contains(fileName), exception.getMessage());
    assertNotNull(exception.getCause(), "Cause");
  }

  @Test
  @DisplayName("A document for which the provider of its file extension gives no playlist is reported as an IOException")
  void reportNoPlaylist(@TempDir Path folder) throws IOException {
    // The SMIL provider gives no playlist for another XML document, without failing
    final Path file = folder.resolve("playlist.smil");
    Files.write(file, "<html xmlns=\"http://www.w3.org/2001/SMIL20/Language\"/>".getBytes(StandardCharsets.UTF_8));

    final IOException exception = assertThrows(IOException.class, () -> SpecificPlaylistFactory.getInstance().readFrom(file));

    assertTrue(exception.getMessage().contains("playlist.smil"), exception.getMessage());
  }

  @Test
  @DisplayName("A file extension which no provider handles gives no playlist")
  void readUnknownExtension(@TempDir Path folder) throws IOException {
    final Path file = folder.resolve("playlist.unknown");
    Files.write(file, "#EXTM3U\nsong.mp3\n".getBytes(StandardCharsets.UTF_8));

    assertNull(SpecificPlaylistFactory.getInstance().readFrom(file));
  }

  @Test
  @DisplayName("A playlist file which does not exist is reported as such")
  void readMissingFile(@TempDir Path folder) {
    assertThrows(NoSuchFileException.class, () -> SpecificPlaylistFactory.getInstance().readFrom(folder.resolve("missing.m3u")));
  }

  @Test
  @DisplayName("The factory can be used by several threads at the same time")
  void useFromSeveralThreads() throws Exception {
    final SpecificPlaylistFactory factory = SpecificPlaylistFactory.getInstance();
    final List<String> expected = providerIds(factory);
    final ExecutorService executor = Executors.newFixedThreadPool(8);
    try {
      final List<Future<Boolean>> results = new ArrayList<>();
      for (int thread = 0; thread < 8; thread++) {
        final boolean reload = thread == 0;
        results.add(executor.submit(() -> {
          for (int i = 0; i < 500; i++) {
            if (reload && i % 50 == 0) {
              factory.reloadProviders();
            }
            if (!expected.equals(providerIds(factory))
              || factory.findProviderById("m3u") == null
              || factory.findProvidersByExtension("playlist.pls").size() != 1) {
              return false;
            }
          }
          return true;
        }));
      }
      for (Future<Boolean> result : results) {
        assertTrue(result.get(60, TimeUnit.SECONDS), "Providers found");
      }
    } finally {
      executor.shutdownNow();
    }
  }

  private static List<String> providerIds(final SpecificPlaylistFactory factory) {
    return factory.getProviders().stream().map(SpecificPlaylistProvider::getId).collect(Collectors.toList());
  }

  @DisplayName("Read playlist formats")
  @ParameterizedTest
  @ValueSource(strings = {"pla", "asx", "b4s", "wpl", "smil", "rss", "atom", "xspf", "rmp", "plist", "pls", "mpcpl", "plp", "m3u"})
  void testReadPlaylist(String extension) throws IOException {
    Map<String, JsonPlaylist> playlistMap = TestUtil.getPlaylistMetadata();

    for (String name : playlistMap.keySet()) {
      if (name.endsWith(extension)) {
        Playlist playlist = TestUtil.readPlaylistFrom(name);
        compare(name, playlistMap.get(name), playlist);
      }
    }
  }

  private static void compare(String name, JsonPlaylist reference, Playlist playlist) {
    assertNotNull(playlist, String.format("Reading playlist %s", name));

    Sequence sequence = playlist.getRootSequence();
    assertNotNull(sequence, String.format("Sequence %s", name));

    if (reference.rootSequence != null) {
      compare(name, reference.rootSequence, playlist.getRootSequence().getComponents());
    }
  }

  private static void compare(String name, List<JsonEntry> references, List<AbstractPlaylistComponent> components) {
    assertNotNull(components, String.format("Components %s", name));

    assertEquals(references.size(), components.size(), String.format("Number of root components in %s", name));
    int n = 0;
    for (JsonEntry jsonEntry : references) {
      compare(name, n, jsonEntry, components.get(n));
      ++n;
    }
  }

  private static void compare(String name, int n, JsonEntry reference, AbstractPlaylistComponent component) {
    assertNotNull(component, String.format("Playlist component %d %s", n, name));

    if (component instanceof Media) {
      Media media = (Media) component;
      Assertions.assertNotNull(media.getSource(), String.format("Media component source %d %s", n, name));
      assertEquals(reference.source, media.getSource().toString(), String.format("Media component source %d %s", n, name));
    } else if (component instanceof Sequence) {
      Sequence sequence = (Sequence) component;
      compare(String.format("%s/sequence[%d]", name, n), reference.sequence, sequence.getComponents());
    } else if (component instanceof Parallel) {
      Parallel sequence = (Parallel) component;
      compare(String.format("%s/parallel[%d]", name, n), reference.parallel, sequence.getComponents());
    }
  }

  @DisplayName("Serialize playlist format")
  @ParameterizedTest
  @ValueSource(strings = {"pla", "asx", "b4s", "wpl", "smil", "rss", "atom", "xspf", "rmp", "plist", "pls", "mpcpl", "plp", "m3u"})
  void testSerializePlaylist(String extension) throws IOException {
    SpecificPlaylistFactory specificPlaylistFactory = SpecificPlaylistFactory.getInstance();
    List<SpecificPlaylistProvider> specificPlaylistProviders = specificPlaylistFactory.findProvidersByExtension("playlist." + extension);
    assertEquals(1, specificPlaylistProviders.size(), String.format("Expect to find exactly 1 playlist provider for <%s>", extension));
    SpecificPlaylist playlist = specificPlaylistProviders.get(0).toSpecificPlaylist(new Playlist());

    try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
      playlist.writeTo(outputStream);
    }
  }

  @Test
  @DisplayName("Playlist provider ID should be unique")
  public void noDuplicateProviderId() {
    List<String> ids = SpecificPlaylistFactory.getInstance().getProviders().stream()
      .map(SpecificPlaylistProvider::getId)
      .collect(Collectors.toList());

    List<String> dupes = findDuplicates(ids);
    if (!dupes.isEmpty()) {
      fail("Found duplicate ID's: " + String.join(", ", dupes));
    }
  }


  private static List<String> findDuplicates(List<String> list) {
    return list.stream()
      .filter(i -> Collections.frequency(list, i) > 1)
      .distinct()
      .collect(Collectors.toList());
  }

  @Test
  @DisplayName("All enumerated playlist-formats should resolve a prover")
  public void supportAllEnumeratedPlaylistFormats() {
    SpecificPlaylistFactory playlistFactory = SpecificPlaylistFactory.getInstance();
    Arrays.stream(PlaylistFormat.values()).forEach(format -> {
      SpecificPlaylistProvider specificPlaylistProvider = playlistFactory.getProvider(format);
      assertNotNull(specificPlaylistProvider, String.format("Failed to resolve SpecificPlaylistProvider for %s", format));
    });
  }

}
