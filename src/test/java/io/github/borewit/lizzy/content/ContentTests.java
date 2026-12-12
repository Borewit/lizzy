package io.github.borewit.lizzy.content;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Content")
public class ContentTests {

  @ParameterizedTest(name = "{0}")
  @DisplayName("A Windows path with a drive letter gives a file URI, on any machine")
  @CsvSource({
    "C:/music/a.mp3, file:/C:/music/a.mp3",
    "C:\\music\\a.mp3, file:/C:/music/a.mp3",
    "d:\\My Music\\caf\u00E9 #1.mp3, file:/d:/My%20Music/caf\u00E9%20%231.mp3",
    "C:/music/../a.mp3, file:/C:/a.mp3",
    "C:/../a.mp3, file:/C:/a.mp3",
    "C:\\music\\..\\..\\.\\a.mp3, file:/C:/a.mp3",
    "C:/music/, file:/C:/music/",
    "C:/music/., file:/C:/music/",
    "C:/music/album/.., file:/C:/music/",
    "C:\\music\\album\\..\\, file:/C:/music/",
    "C:/.., file:/C:/",
    "C:/, file:/C:/"})
  public void windowsPath(final String location, final String expected) throws Exception {
    assertEquals(expected, new Content(location).getURI().toString(), "URI");
    assertEquals(expected, new Content(location).getURL().toString(), "URL");
    assertEquals(location, new Content(location).toString(), "Location");
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A URI is kept as it is")
  @CsvSource({
    "http://example.com/a%20b.mp3",
    "file:///C:/music/a.mp3",
    "mms://example.com/stream",
    "c:relative.mp3"})
  public void uri(final String location) throws Exception {
    assertEquals(URI.create(location).normalize(), new Content(location).getURI());
  }

  @Test
  @DisplayName("A relative path gives the file URI of that path")
  public void relativePath() throws Exception {
    assertEquals(new File("music/a b.mp3").toURI(), new Content("music/a b.mp3").getURI());
  }

  @Test
  @DisplayName("Changing the location changes the URI and the URL")
  public void changeLocation() throws Exception {
    final Content content = new Content("http://example.com/old.mp3");
    content.getURI();
    content.getURL();

    content.setURL("http://example.com/text.mp3");
    assertEquals("http://example.com/text.mp3", content.getURI().toString());
    assertEquals("http://example.com/text.mp3", content.getURL().toString());

    content.setURL(new URL("http://example.com/url.mp3"));
    assertEquals("http://example.com/url.mp3", content.getURI().toString());
    assertEquals("http://example.com/url.mp3", content.getURL().toString());

    content.setURI(URI.create("http://example.com/uri.mp3"));
    assertEquals("http://example.com/uri.mp3", content.getURI().toString());
    assertEquals("http://example.com/uri.mp3", content.getURL().toString());
  }

  @Test
  @DisplayName("A content is only equal to a content with the same location")
  public void equality() {
    final String location = "http://example.com/a.mp3";
    assertEquals(new Content(location), new Content(URI.create(location)));
    assertEquals(new Content(location).hashCode(), new Content(URI.create(location)).hashCode());
    assertNotEquals(new Content(location), new Content("http://example.com/b.mp3"));
    assertFalse(new Content(location).equals((Object) location));
    assertFalse(new Content(location).equals((Object) URI.create(location)));
  }

  @Test
  @DisplayName("Connecting is tried again after it failed")
  public void connectAgain(@TempDir final Path folder) throws Exception {
    final Path file = folder.resolve("a.mp3");
    final Content content = new Content(file.toUri());
    assertThrows(IOException.class, content::connect);
    assertFalse(content.isValid());

    Files.write(file, new byte[3]);
    content.connect();
    assertTrue(content.isValid());
    assertEquals(3L, content.getLength());

    content.setURL(folder.resolve("b.mp3").toUri().toString());
    assertFalse(content.isValid(), "Another location");
    assertEquals(-1L, content.getLength(), "Length of the previous location");
  }

  @Test
  @DisplayName("Metadata which has been set is kept when the location changes, and when it is set again")
  public void keepMetadata(@TempDir final Path folder) throws Exception {
    final Content content = new Content("a.mp3");
    content.setLength(5L);
    content.setDuration(1000L);
    content.setURL("b.mp3");
    assertEquals(5L, content.getLength());
    assertEquals(1000L, content.getDuration());

    final String location = Files.write(folder.resolve("a.mp3"), new byte[3]).toUri().toString();
    content.setURL(location);
    content.connect();
    content.setURL(location);
    assertTrue(content.isValid());
    assertEquals(3L, content.getLength());

    content.setLength(7L);
    content.setURL("c.mp3");
    assertEquals(7L, content.getLength(), "Set after connecting");
  }

  @Test
  @DisplayName("A server which closes the connection without response is an error")
  public void noResponse() throws Exception {
    try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getLoopbackAddress())) {
      final Thread thread = new Thread(() -> {
        try {
          while (true) {
            server.accept().close();
          }
        } catch (IOException e) {
          // The test has ended
        }
      });
      thread.setDaemon(true);
      thread.start();

      final Content content = new Content(new URL("http", server.getInetAddress().getHostAddress(), server.getLocalPort(), "/a.mp3"));
      assertThrows(IOException.class, content::connect);
      assertFalse(content.isValid());
    }
  }

  @Test
  @DisplayName("A JAR file which is not local is refused, as its download has no timeout")
  public void refuseRemoteJar() {
    final Content content = new Content("jar:http://localhost:1/media.jar!/a.mp3");
    final IOException exception = assertThrows(IOException.class, content::connect);
    assertTrue(exception.getMessage().contains("not local"), exception.toString());
    assertFalse(content.isValid());
  }

  @Test
  @DisplayName("Connecting to an entry of a local JAR file reads its length")
  public void localJar(@TempDir final Path folder) throws Exception {
    final Path jar = folder.resolve("media.jar");
    try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
      zip.putNextEntry(new ZipEntry("a.mp3"));
      zip.write(new byte[3]);
      zip.closeEntry();
    }
    final Content content = new Content("jar:" + jar.toUri() + "!/a.mp3");
    content.connect();
    assertTrue(content.isValid());
    assertEquals(3L, content.getLength());
  }
}
