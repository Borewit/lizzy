package io.github.borewit.lizzy.playlist.plist;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.SpecificPlaylist;
import io.github.borewit.lizzy.util.TestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Property list (p-list) Tests")
public class PlistPlaylistTests {

  public static final String test01_item0_url = "file://localhost/Users/niel/Music/iTunes/iTunes%20Music/Count%20Basie%20&%20His%20Orchestra/Prime%20Time/03%20Sweet%20Georgia%20Brown.m4p";

  @Test
  @DisplayName("Read from p-list playlist file")
  public void readPlist() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("plist/test01.plist");
    assertNotNull(playlist, "playlist");
    assertEquals(1, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, test01_item0_url);
  }

  @Test
  @DisplayName("Read iTunesMusicLibrary.xml")
  public void readITunesMusicLibrary() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("plist/iTunesMusicLibrary.xml");
    assertNotNull(playlist, "playlist");
    assertEquals(6, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 1, "file://localhost/Users/z/Music/iTunes/iTunes%20Media/TV%20Shows/Onion%20News%20Network/Season%201/101%20Interview%20With%20the%20Onion%20News%20Network%20(HD).m4v");
  }

  @Test
  @DisplayName("Write to p-list playlist file")
  public void writePlist() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("plist/test01.plist");
    PlistProvider plistProvider = new PlistProvider();
    assertEquals(1, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, test01_item0_url);
    byte[] plistData;
    try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
      SpecificPlaylist specificPlaylist = plistProvider.toSpecificPlaylist(playlist);
      specificPlaylist.writeTo(byteArrayOutputStream);
      plistData = byteArrayOutputStream.toByteArray();
    }
    System.out.println(new String(plistData));
    try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(plistData)) {
      Playlist writtenPlaylist = plistProvider.readFrom(byteArrayInputStream).toPlaylist();
      assertEquals(1, writtenPlaylist.getRootSequence().getComponents().size());
      TestUtil.checkPlaylistItemSource(writtenPlaylist, 0, test01_item0_url);
    }
  }

  @Test
  @DisplayName("The size and the modification date of a track are read without a duration")
  public void readTrackWithoutTotalTime() throws IOException {
    final String plist = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
      + "<plist version=\"1.0\"><dict>"
      + "<key>Tracks</key><dict><key>1</key><dict>"
      + "<key>Track ID</key><integer>1</integer>"
      + "<key>Size</key><integer>4096</integer>"
      + "<key>Date Modified</key><date>2020-01-02T03:04:05Z</date>"
      + "<key>Location</key><string>file:///music/a.mp3</string>"
      + "</dict></dict>"
      + "<key>Playlists</key><array><dict><key>Playlist Items</key><array>"
      + "<dict><key>Track ID</key><integer>1</integer></dict>"
      + "</array></dict></array>"
      + "</dict></plist>";

    final Content content = firstContent(new PlistProvider().readFrom(new ByteArrayInputStream(plist.getBytes(StandardCharsets.UTF_8))).toPlaylist());

    assertEquals(4096L, content.getLength(), "Length");
    assertEquals(Instant.parse("2020-01-02T03:04:05Z").toEpochMilli(), content.getLastModified(), "Last modified");
    assertEquals(-1L, content.getDuration(), "Duration");
  }

  @Test
  @DisplayName("A size and a duration which do not fit in 32 bits are written as they are")
  public void writeLargeSizeAndDuration() throws IOException {
    final long size = 5_000_000_000L;
    final long duration = 3_000_000_000L;
    final Content original = new Content("file:///music/a.flac");
    original.setLength(size);
    original.setDuration(duration);
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(original));
    final PlistProvider plistProvider = new PlistProvider();
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    plistProvider.toSpecificPlaylist(playlist).writeTo(out);

    final Content content = firstContent(plistProvider.readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist());
    assertEquals(size, content.getLength(), "Length");
    assertEquals(duration, content.getDuration(), "Duration");
  }

  @ParameterizedTest(name = "{0}, XML declaration: {1}")
  @DisplayName("A UTF-16 property list with a byte order mark is read, with or without XML declaration")
  @CsvSource({"UTF-16LE, false", "UTF-16BE, false", "UTF-16LE, true", "UTF-16BE, true"})
  public void readUtf16(final String encoding, final boolean declaration) throws IOException {
    final String location = "file:///music/caf\u00e9 \u65e5\u672c.mp3";
    final String plist = "\uFEFF" + (declaration ? "<?xml version=\"1.0\" encoding=\"UTF-16\"?>\n" : "\n ")
      + "<plist version=\"1.0\"><dict>"
      + "<key>Tracks</key><dict><key>1</key><dict><key>Track ID</key><integer>1</integer>"
      + "<key>Location</key><string>" + location + "</string></dict></dict>"
      + "<key>Playlists</key><array><dict><key>Playlist Items</key><array>"
      + "<dict><key>Track ID</key><integer>1</integer></dict></array></dict></array>"
      + "</dict></plist>";

    final Playlist playlist = new PlistProvider().readFrom(new ByteArrayInputStream(plist.getBytes(encoding))).toPlaylist();

    assertEquals(location, firstContent(playlist).toString());
  }

  @Test
  @DisplayName("Malformed UTF-16 is refused")
  public void refuseMalformedUtf16() {
    final ByteArrayOutputStream plist = new ByteArrayOutputStream();
    plist.writeBytes("\uFEFF<plist version=\"1.0\"><string>a".getBytes(StandardCharsets.UTF_16BE));
    plist.writeBytes(new byte[]{(byte) 0xD8, 0}); // Unpaired surrogate
    plist.writeBytes("b</string></plist>".getBytes(StandardCharsets.UTF_16BE));

    final IOException exception = assertThrows(IOException.class, () -> new PlistProvider().readFrom(new ByteArrayInputStream(plist.toByteArray())));
    assertTrue(exception.getCause() instanceof CharacterCodingException, exception.toString());
  }

  @Test
  @DisplayName("UTF-32LE, of which the byte order mark starts as the one of UTF-16LE, is left to the parser")
  public void readUtf32() throws IOException {
    final String location = "file:///music/" + new String(Character.toChars(0x2D800)) + ".mp3"; // Not valid as UTF-16
    final String plist = "\uFEFF<?xml version=\"1.0\" encoding=\"UTF-32LE\"?>"
      + "<plist version=\"1.0\"><dict>"
      + "<key>Tracks</key><dict><key>1</key><dict><key>Track ID</key><integer>1</integer>"
      + "<key>Location</key><string>" + location + "</string></dict></dict>"
      + "<key>Playlists</key><array><dict><key>Playlist Items</key><array>"
      + "<dict><key>Track ID</key><integer>1</integer></dict></array></dict></array>"
      + "</dict></plist>";

    final Playlist playlist = new PlistProvider().readFrom(new ByteArrayInputStream(plist.getBytes("UTF-32LE"))).toPlaylist();

    assertEquals(location, firstContent(playlist).toString());
  }

  private static Content firstContent(final Playlist playlist) {
    return ((Media) playlist.getRootSequence().getComponents().get(0)).getSource();
  }
}
