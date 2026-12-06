package io.github.borewit.lizzy.playlist.mpcpl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("MPCPL entry index")
public class MpcplEntryIndexTests {

  @Test
  @DisplayName("Entries are read by their index, which starts at 1")
  public void readEntries() throws IOException {
    final MPCPL mpcpl = read("MPCPLAYLIST\n2,type,0\n2,filename,second.mp3\n1,type,0\n1,filename,first.mp3\n");

    assertNotNull(mpcpl, "Playlist read");
    assertEquals(2, mpcpl.getResources().size(), "Number of entries");
    assertEquals("first.mp3", mpcpl.getResources().get(0).getFilename());
    assertEquals("second.mp3", mpcpl.getResources().get(1).getFilename());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("An entry index which is not a number from 1 to the highest index is malformed")
  @ValueSource(strings = {"0,filename,a.mp3", "-1,filename,a.mp3", "x,filename,a.mp3", "1000001,filename,a.mp3", "2147483647,filename,a.mp3", "99999999999999999999,filename,a.mp3"})
  public void rejectInvalidIndex(final String entry) throws IOException {
    assertNull(read("MPCPLAYLIST\n" + entry + "\n"), "Playlist read");
  }

  private static MPCPL read(final String content) throws IOException {
    return (MPCPL) new MPCPLProvider().readFrom(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
  }
}
