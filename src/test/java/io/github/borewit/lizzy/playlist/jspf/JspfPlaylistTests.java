package io.github.borewit.lizzy.playlist.jspf;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.SpecificPlaylist;
import io.github.borewit.lizzy.util.TestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("JSPF Playlist Tests")
public class JspfPlaylistTests {

  @Test
  @DisplayName("Read JSPF playlist file")
  public void readReferenceJspf() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("jspf/playlist.jspf");
    assertNotNull(playlist, "playlist");
    assertEquals(2, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "http://example.com/track1");
    TestUtil.checkPlaylistItemSource(playlist, 1, "http://example.com/track2");
  }

  @Test
  @DisplayName("Write JSPF playlist file")
  public void writeJSPF() throws IOException {
    writeJSPF("jspf/playlist.jspf");
  }

  private static void writeJSPF(String testFile) throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom(testFile);
    JspfProvider jspfProvider = new JspfProvider();
    byte[] serializedData;
    try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
      SpecificPlaylist specificPlaylist = jspfProvider.toSpecificPlaylist(playlist);
      specificPlaylist.writeTo(byteArrayOutputStream);
      serializedData = byteArrayOutputStream.toByteArray();
    }
    Playlist checkWrittenPlaylist;
    try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(serializedData)) {
      SpecificPlaylist m3uPlaylist = jspfProvider.readFrom(byteArrayInputStream);
      assertNotNull(m3uPlaylist, "Read written JSPF playlist");
      checkWrittenPlaylist = m3uPlaylist.toPlaylist();
    }
    assertEquals(2, checkWrittenPlaylist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(checkWrittenPlaylist, 0, "http://example.com/track1");
  }

  @Test
  @DisplayName("Read a JSPF playlist as specified, and write every property")
  public void standardJspf() throws IOException {
    final Path path = TestUtil.sampleFolderPath.resolve("jspf").resolve("standard.jspf");
    final SpecificPlaylist jspf = new JspfProvider().readFrom(new ByteArrayInputStream(Files.readAllBytes(path)));

    final Playlist playlist = jspf.toPlaylist();
    assertEquals(2, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "http://example.com/1.ogg");
    TestUtil.checkPlaylistItemSource(playlist, 1, "http://example.com/2.mp3");
    assertEquals(2500L, ((Media) playlist.getRootSequence().getComponents().get(0)).getSource().getDuration());

    final ObjectMapper mapper = new ObjectMapper();
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    jspf.writeTo(out);
    assertEquals(mapper.readTree(path.toFile()), mapper.readTree(out.toByteArray()));
  }

  @Test
  @DisplayName("A generic playlist is written as specified")
  public void writeStandardJspf() throws IOException {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content("http://example.com/a.mp3")));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    new JspfProvider().toSpecificPlaylist(playlist).writeTo(out);
    assertEquals("{\"playlist\":{\"track\":[{\"location\":[\"http://example.com/a.mp3\"]}]}}", new String(out.toByteArray(), StandardCharsets.UTF_8));
  }

  @ParameterizedTest
  @DisplayName("Another JSON document is not a JSPF playlist")
  @ValueSource(strings = {"{}", "{\"name\":\"a\"}", "[]", "{\"playlist\":[]}"})
  public void notJspf(final String json) {
    assertThrows(IOException.class, () -> new JspfProvider().readFrom(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))));
  }

  @Test
  @DisplayName("A number in an unknown property is kept as it is")
  public void keepNumber() throws IOException {
    final String json = "{\"playlist\":{\"track\":[],\"extension\":{\"http://example.com\":[{\"ratio\":0.1234567890123456789}]}}}";
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    new JspfProvider().readFrom(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))).writeTo(out);
    assertEquals(json, new String(out.toByteArray(), StandardCharsets.UTF_8));
  }
}
