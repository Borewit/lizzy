package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.internal.ProjectInfo;
import io.github.borewit.lizzy.playlist.plp.PLPProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Metadata on the generator in written playlists")
public class GeneratorMetadataTests {

  @ParameterizedTest(name = "{0}")
  @DisplayName("A written playlist names the current project, and no person as author or copyright holder")
  @ValueSource(strings = {"rmp", "rss", "atom"})
  public void writeProjectMetadata(final String providerId) throws IOException {
    final String written = write(providerId);

    assertTrue(written.contains(ProjectInfo.URL), written);
    final String lowerCase = written.toLowerCase();
    assertFalse(lowerCase.contains("sourceforge"), written);
    assertFalse(lowerCase.contains("copyright"), written);
    assertFalse(lowerCase.contains("author"), written);
    assertFalse(lowerCase.contains("contact"), written);
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("No written playlist refers to the former project site")
  @ValueSource(strings = {"asx", "atom", "b4s", "jspf", "m3u", "m3u8", "mpcpl", "plist", "plp", "pls", "rmp", "rss", "smil", "wpl", "xspf"})
  public void noFormerProjectSite(final String providerId) throws IOException {
    final String written = write(providerId).toLowerCase();

    assertFalse(written.contains("sourceforge"), written);
    assertFalse(written.contains("lizzy.sf.net"), written);
  }

  private static String write(final String providerId) throws IOException {
    final Playlist playlist = new Playlist();
    final Media media = new Media();
    media.setSource(new Content("http://example.com/song.mp3"));
    playlist.getRootSequence().addComponent(media);

    final SpecificPlaylistProvider provider = SpecificPlaylistFactory.getInstance().findProviderById(providerId);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    provider.toSpecificPlaylist(playlist).writeTo(out);
    // A PLP playlist is written as UTF-16
    final Charset charset = provider instanceof PLPProvider ? PLPProvider.TextEncoding : StandardCharsets.UTF_8;
    return new String(out.toByteArray(), charset);
  }
}
