package io.github.borewit.lizzy.smoke;

import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.SpecificPlaylist;
import io.github.borewit.lizzy.playlist.SpecificPlaylistFactory;
import io.github.borewit.lizzy.playlist.SpecificPlaylistProvider;
import io.github.borewit.lizzy.playlist.UnmappableTextException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Checks that Lizzy works on the lowest Java version it supports, on which the JUnit tests cannot run.
 * Reads every sample playlist, and writes it in every playlist format and reads that back.
 * Exits with status 1 if any of that fails.
 */
public final class SmokeTest {

  private SmokeTest() {
  }

  public static void main(final String[] args) throws IOException {
    final Path samples = Paths.get(args[0]);
    final SpecificPlaylistFactory factory = SpecificPlaylistFactory.getInstance();
    final List<SpecificPlaylistProvider> providers = factory.getProviders();
    final List<String> failures = new ArrayList<>();
    int conversions = 0;

    final List<Path> paths;
    try (Stream<Path> files = Files.walk(samples)) {
      paths = files
        .filter(Files::isRegularFile)
        .filter(file -> !file.getFileName().toString().startsWith("."))
        .filter(file -> !file.getFileName().toString().endsWith(".json"))
        .sorted()
        .collect(Collectors.toList());
    }

    for (final Path path : paths) {
      final String name = samples.relativize(path).toString();
      final Playlist playlist;
      try {
        final SpecificPlaylist specificPlaylist = factory.readFrom(path);
        if (specificPlaylist == null) {
          failures.add(name + ": not read");
          continue;
        }
        playlist = specificPlaylist.toPlaylist();
      } catch (Exception e) {
        failures.add(name + ": " + e);
        continue;
      }
      for (final SpecificPlaylistProvider provider : providers) {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
          provider.toSpecificPlaylist(playlist).writeTo(out);
        } catch (UnmappableTextException | IllegalArgumentException e) {
          // A playlist format which cannot hold the characters or the structure of the sample
          continue;
        } catch (Exception e) {
          failures.add(name + " as " + provider.getId() + ": " + e);
          continue;
        }
        // Whatever Lizzy has written, it must read back
        try {
          if (provider.readFrom(new ByteArrayInputStream(out.toByteArray())) == null) {
            failures.add(name + " as " + provider.getId() + ": not read back");
          }
          conversions++;
        } catch (Exception e) {
          failures.add(name + " as " + provider.getId() + ", read back: " + e);
        }
      }
    }

    System.out.printf("Java %s: %d samples read, %d conversions written and read back, %d failures%n",
      System.getProperty("java.version"), paths.size(), conversions, failures.size());
    failures.forEach(failure -> System.out.println("  " + failure));
    if (!failures.isEmpty() || conversions == 0) {
      System.exit(1);
    }
  }
}
