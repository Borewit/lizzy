package io.github.borewit.lizzy.playlist.pla;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("PLA Playlist Tests")
public class PlaPlaylistTests {

  private static final String LONGEST_NAME = name(255);

  @Test
  @DisplayName("File names are read without the padding of their frame")
  public void readWithoutPadding() throws IOException {
    final byte[] written = write("\\Music\\first.mp3", "\\Music\\café Ж.mp3");
    assertEquals(3 * 512, written.length, "Size written");

    final PLA pla = (PLA) new PLAProvider().readFrom(new ByteArrayInputStream(written));

    assertNotNull(pla, "Playlist read");
    assertEquals(Arrays.asList("\\Music\\first.mp3", "\\Music\\café Ж.mp3"), pla.getFilenames());
  }

  @Test
  @DisplayName("A file name of 255 characters fills its frame")
  public void writeLongestName() throws IOException {
    final PLA pla = (PLA) new PLAProvider().readFrom(new ByteArrayInputStream(write(LONGEST_NAME)));

    assertNotNull(pla, "Playlist read");
    assertEquals(Collections.singletonList(LONGEST_NAME), pla.getFilenames());
  }

  @Test
  @DisplayName("A file name longer than 255 characters is rejected, and nothing is written")
  public void rejectTooLongName() {
    final PLA pla = (PLA) new PLAProvider().toSpecificPlaylist(playlist("first.mp3", name(256)));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    final IOException exception = assertThrows(IOException.class, () -> pla.writeTo(out));

    assertTrue(exception.getMessage().contains("255"), exception.getMessage());
    assertEquals(0, out.size(), "Number of bytes written");
  }

  @Test
  @DisplayName("A stream which gives a few bytes at a time is read completely")
  public void readFromSlowStream() throws IOException {
    final byte[] written = write("first.mp3", "second.mp3");
    final InputStream slow = new FilterInputStream(new ByteArrayInputStream(written)) {
      @Override
      public int read(final byte[] b, final int off, final int len) throws IOException {
        return super.read(b, off, Math.min(len, 100));
      }
    };

    final PLA pla = (PLA) new PLAProvider().readFrom(slow);

    assertNotNull(pla, "Playlist read");
    assertEquals(Arrays.asList("first.mp3", "second.mp3"), pla.getFilenames());
  }

  private static String name(final int length) {
    final char[] chars = new char[length - 4];
    Arrays.fill(chars, 'a');
    return new String(chars) + ".mp3";
  }

  private static Playlist playlist(final String... locations) {
    final Playlist playlist = new Playlist();
    for (String location : locations) {
      playlist.getRootSequence().addComponent(new Media(new Content(location)));
    }
    return playlist;
  }

  private static byte[] write(final String... locations) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    new PLAProvider().toSpecificPlaylist(playlist(locations)).writeTo(out);
    return out.toByteArray();
  }
}
