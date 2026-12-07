package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.playlist.asx.AsxPlaylistAdapter;
import io.github.borewit.lizzy.playlist.asx.AsxProvider;
import io.github.borewit.lizzy.playlist.mpcpl.MPCPL;
import io.github.borewit.lizzy.playlist.mpcpl.MPCPLProvider;
import io.github.borewit.lizzy.playlist.pls.PLS;
import io.github.borewit.lizzy.playlist.pls.PLSProvider;
import io.github.borewit.lizzy.playlist.smil20.xml.DurationValueXmlAdapter;
import io.github.borewit.lizzy.playlist.xml.asx.ENTRY;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * In Turkish the lower case of <code>I</code> is not <code>i</code>, and the upper case of <code>i</code> is not <code>I</code>.
 */
@DisplayName("Reading a playlist does not depend on the locale of the system")
@ResourceLock(Resources.LOCALE)
public class LocaleIndependenceTests {

  private Locale systemLocale;

  @BeforeEach
  public void useTurkishLocale() {
    systemLocale = Locale.getDefault();
    Locale.setDefault(new Locale("tr", "TR"));
  }

  @AfterEach
  public void restoreLocale() {
    Locale.setDefault(systemLocale);
  }

  @Test
  @DisplayName("PLS keys in upper case")
  public void readPls() throws IOException {
    final PLS pls = (PLS) new PLSProvider().readFrom(stream("[playlist]\nFILE1=song.mp3\nTITLE1=Song\nLENGTH1=20\nNUMBEROFENTRIES=1\nVERSION=2\n"));

    assertNotNull(pls, "Playlist read");
    assertEquals(1, pls.getResources().size(), "Number of entries");
    assertEquals("song.mp3", pls.getResources().get(0).getLocation());
    assertEquals("Song", pls.getResources().get(0).getName());
    assertEquals(20L, pls.getResources().get(0).getLength());
  }

  @Test
  @DisplayName("MPCPL keys in upper case")
  public void readMpcpl() throws IOException {
    final MPCPL mpcpl = (MPCPL) new MPCPLProvider().readFrom(stream("MPCPLAYLIST\n1,TYPE,0\n1,FILENAME,song.mp3\n"));

    assertNotNull(mpcpl, "Playlist read");
    assertEquals(1, mpcpl.getResources().size(), "Number of entries");
    assertEquals("song.mp3", mpcpl.getResources().get(0).getFilename());
  }

  @Test
  @DisplayName("ASX elements and attributes in lower case")
  public void readAsx() throws IOException {
    final String asx = "<asx version=\"3.0\"><entry><title>Song</title><ref href=\"http://example.com/song.mp3\"/></entry></asx>";

    final AsxPlaylistAdapter adapter = (AsxPlaylistAdapter) new AsxProvider().readFrom(stream(asx));

    assertNotNull(adapter, "Playlist read");
    assertEquals("3.0", adapter.getAsx().getVERSION());
    final ENTRY entry = (ENTRY) adapter.getAsx().getENTRYOrENTRYREF().get(0);
    assertEquals("Song", entry.getTITLE());
    final Playlist playlist = adapter.toPlaylist();
    assertEquals(1, playlist.getRootSequence().getComponentsNumber(), "Number of entries");
    assertEquals("http://example.com/song.mp3", ((Media) playlist.getRootSequence().getComponents().get(0)).getSource().toString());
  }

  @Test
  @DisplayName("SMIL duration with its unit in upper case")
  public void readSmilDuration() {
    assertEquals(120_000L, new DurationValueXmlAdapter().unmarshal("2MIN"));
  }

  private static ByteArrayInputStream stream(final String content) {
    return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
  }
}
