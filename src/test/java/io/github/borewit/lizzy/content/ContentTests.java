package io.github.borewit.lizzy.content;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.File;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
