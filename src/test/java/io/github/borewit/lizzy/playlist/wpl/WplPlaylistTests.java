package io.github.borewit.lizzy.playlist.wpl;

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
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("WPL Playlist Tests")
public class WplPlaylistTests {

  @Test
  @DisplayName("Read WPL playlist file")
  public void readWplPlaylist() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("wpl/test01.wpl");
    assertNotNull(playlist, "playlist");
    assertEquals(10, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "expo2008\\edyoh_def.wmv");
    TestUtil.checkPlaylistItemSource(playlist, 1, "expo2008\\le loup est revenu_0001.wmv");
    TestUtil.checkPlaylistItemSource(playlist, 2, "expo2008\\franzyn_def.wmv");
    TestUtil.checkPlaylistItemSource(playlist, 3, "expo2008\\chorale.wmv");
  }

  @Test
  @DisplayName("Read WPL playlist with media having cid & tid attributes")
  public void readWplPlaylistWithCidAndTid() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("wpl/test03.wpl");
    assertNotNull(playlist, "playlist");
    assertEquals(1, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "laure.wma");
  }

  @Test
  @DisplayName("Write to WPL playlist file")
  public void writeWpl() throws IOException {
    writeWpl("asx/test01.asx");
  }

  @Test
  @DisplayName("Read WPL Playlist: 2seq.wpl")
  public void read_2seq() throws Exception {
    Playlist wplPlaylist = TestUtil.readPlaylistFrom("wpl/2seq.wpl");
    assertNotNull(wplPlaylist, "PlaylistFactory should read and construct M3U playlist");
    assertEquals(4, wplPlaylist.getRootSequence().getComponents().size(), "M3U playlist contains 2 tracks");
    TestUtil.checkPlaylistItemSource(wplPlaylist, 1, "D:\\Tak to By\u0142o\\29-05-2010\\ABBA - Waterloo.wav");
  }

  @Test
  @DisplayName("Read WPL Playlist: playlist.wpl")
  public void read_playlist() throws Exception {
    Playlist wplPlaylist = TestUtil.readPlaylistFrom("wpl/playlist.wpl");
    assertNotNull(wplPlaylist, "PlaylistFactory should read and construct M3U playlist");
    assertEquals(2, wplPlaylist.getRootSequence().getComponents().size(), "M3U playlist contains 2 tracks");
  }

  private static void writeWpl(String testFile) throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom(testFile);
    final WplProvider smilProvider = new WplProvider();
    final byte[] smilData;
    try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
      SpecificPlaylist specificPlaylist = smilProvider.toSpecificPlaylist(playlist);
      specificPlaylist.writeTo(byteArrayOutputStream);
      smilData = byteArrayOutputStream.toByteArray();
    }
    try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(smilData)) {
      Playlist writtenPlaylist = smilProvider.readFrom(byteArrayInputStream).toPlaylist();
      assertEquals(1, writtenPlaylist.getRootSequence().getComponents().size());
      TestUtil.checkPlaylistItemSource(writtenPlaylist, 0, "http://www.johnsmith.com/media/Raging_Tango.mp3");
    }
  }

  @Test
  @DisplayName("The metadata of a WPL playlist is kept")
  public void keepMetadata() throws IOException {
    final String wpl = "<?wpl version=\"1.0\"?>\n<smil><head><author>Me</author><title>Caf\u00e9</title><meta name=\"ItemCount\" content=\"1\"/></head>"
      + "<body><seq><media src=\"a.mp3\" albumTitle=\"Album\" albumArtist=\"Band\" trackTitle=\"Song\" trackArtist=\"Singer\" duration=\"1000\" cid=\"C\" tid=\"T\"/></seq></body></smil>";
    final String written = write(new WplProvider().readFrom(new ByteArrayInputStream(wpl.getBytes(StandardCharsets.UTF_8))));

    assertTrue(written.startsWith("<?wpl version=\"1.0\"?>"), written);
    assertFalse(written.contains("xmlns"), written);
    for (String expected : new String[]{"<author>Me</author>", "<title>Caf\u00e9</title>", "name=\"ItemCount\"", "src=\"a.mp3\"", "albumTitle=\"Album\"",
      "albumArtist=\"Band\"", "trackTitle=\"Song\"", "trackArtist=\"Singer\"", "duration=\"1000\"", "cid=\"C\"", "tid=\"T\""}) {
      assertTrue(written.contains(expected), expected + " in " + written);
    }
  }

  @Test
  @DisplayName("A generic playlist is written as a single sequence of media")
  public void writeGenericPlaylist() throws IOException {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content("a.mp3")));
    final Media repeated = new Media(new Content("b.mp3"));
    repeated.setRepeatCount(2f);
    playlist.getRootSequence().addComponent(repeated);

    assertEquals("<?wpl version=\"1.0\"?><smil><body><seq><media src=\"a.mp3\"/><media src=\"b.mp3\" repeatCount=\"2.0\"/></seq></body></smil>",
      write(new WplProvider().toSpecificPlaylist(playlist)).replaceAll(">\\s+<", "><").trim());
  }

  @ParameterizedTest
  @DisplayName("A WPL playlist is read back in the text encoding it was written in")
  @ValueSource(strings = {"UTF-8", "windows-1252", "US-ASCII", "UTF-16"})
  public void readBackInTextEncoding(final String encoding) throws IOException {
    final String location = "Caf\u00e9 \u65e5\u672c.mp3";
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content(location)));
    final WplProvider writer = new WplProvider();
    writer.setTextEncoding(Charset.forName(encoding));
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    writer.toSpecificPlaylist(playlist).writeTo(out);

    TestUtil.checkPlaylistItemSource(writer.readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist(), 0, location);
    TestUtil.checkPlaylistItemSource(new WplProvider().readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist(), 0, location);
  }

  private static String write(final SpecificPlaylist playlist) throws IOException {
    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    playlist.writeTo(out);
    return new String(out.toByteArray(), StandardCharsets.UTF_8);
  }
}
