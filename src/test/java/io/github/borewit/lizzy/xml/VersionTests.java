package io.github.borewit.lizzy.xml;

import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.rss.RSSProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Version")
public class VersionTests {

  /**
   * The version of the project, passed by the build.
   */
  private static String projectVersion() {
    final String version = System.getProperty("lizzy.version");
    assertNotNull(version, "System property lizzy.version, set by the Gradle test task");
    final int qualifier = version.indexOf('-');
    return qualifier < 0 ? version : version.substring(0, qualifier);
  }

  @Test
  @DisplayName("The current version is the version of the build")
  public void currentVersion() {
    assertEquals(projectVersion(), Version.CURRENT.toString());
  }

  @Test
  @DisplayName("A generated playlist names the version of the build")
  public void versionInGeneratedPlaylist() throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    new RSSProvider().toSpecificPlaylist(new Playlist()).writeTo(out);

    final String rss = out.toString(StandardCharsets.UTF_8.name());
    assertTrue(rss.contains("<generator>Lizzy v" + projectVersion() + "</generator>"), rss);
  }

  @Test
  @DisplayName("Versions are compared by each number, whatever its size")
  public void compare() {
    assertEquals(0, new Version(4, 2, 0).compareTo(Version.valueOf("4.2.0")));
    assertTrue(new Version(4, 2, 1).compareTo(new Version(4, 10, 0)) < 0);
    assertTrue(new Version(1, 0, 1024).compareTo(new Version(1, 0, 0)) > 0);
    assertTrue(new Version(2048, 0, 0).compareTo(new Version(1, 0, 0)) > 0);
    assertNotEquals(new Version(1, 0, 1024), new Version(1, 0, 0));
    assertEquals(new Version(1, 0, 1024), new Version(1, 0, 1024));
  }
}
