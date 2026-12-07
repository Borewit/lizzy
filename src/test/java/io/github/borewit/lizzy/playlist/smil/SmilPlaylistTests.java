package io.github.borewit.lizzy.playlist.smil;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.AbstractPlaylistComponent;
import io.github.borewit.lizzy.playlist.AbstractTimeContainer;
import io.github.borewit.lizzy.playlist.Media;
import io.github.borewit.lizzy.playlist.Parallel;
import io.github.borewit.lizzy.playlist.Playlist;
import io.github.borewit.lizzy.playlist.Sequence;
import io.github.borewit.lizzy.playlist.SpecificPlaylist;
import io.github.borewit.lizzy.playlist.SpecificPlaylistFactory;
import io.github.borewit.lizzy.playlist.smil20.SmilProvider;
import io.github.borewit.lizzy.playlist.smil20.xml.RepeatValueXmlAdapter;
import io.github.borewit.lizzy.util.TestUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SMIL Playlist Tests")
public class SmilPlaylistTests {

  @Test
  @DisplayName("Read SMIL playlist file")
  public void readSmilPlaylist() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("smil/test01.smil");
    assertNotNull(playlist, "playlist");
    assertEquals(2, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "http://example.com/foo.mp3");
    TestUtil.checkPlaylistItemSource(playlist, 1, "http://example.com/bar.mp3");
  }

  @Test
  @DisplayName("Read SMIL playlist with \"indefinite\" repeat count")
  public void readSmilPlaylistWithIndefiniteRepeatValue() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("smil/test02.smil");
    assertNotNull(playlist, "playlist");
    final List<AbstractPlaylistComponent> root = playlist.getRootSequence().getComponents();
    assertEquals(3, root.size(), "Number of root components");

    final Sequence images = (Sequence) root.get(0);
    assertTrue(images.getRepeatCount() < 0, "First sequence is repeated indefinitely");
    assertEquals(Arrays.asList("image1.jpg", "image2.jpg"), sources(images));

    final Sequence audio = (Sequence) root.get(1);
    assertEquals(1.0f, audio.getRepeatCount(), "Repeat count of the second sequence");
    assertEquals(Arrays.asList("http://example.com/foo.mp3", "http://example.com/bar.mp3"), sources(audio));

    final Parallel parallel = (Parallel) root.get(2);
    assertEquals(2, parallel.getComponents().size(), "Number of components played at the same time");
    final Media liar = (Media) parallel.getComponents().get(0);
    assertEquals("liar.wav", liar.getSource().toString());
    assertTrue(liar.getRepeatCount() < 0, "Media is repeated indefinitely");
    final Sequence nested = (Sequence) parallel.getComponents().get(1);
    assertTrue(nested.getRepeatCount() < 0, "Nested sequence is repeated indefinitely");
    assertEquals(Arrays.asList("image1.jpg", "image2.jpg"), sources(nested));
  }

  @Test
  @DisplayName("Read the repeat count of a sequence, and keep it when writing")
  public void readAndWriteRepeatCount() throws IOException {
    final String smil = "<smil><body><seq repeatCount=\"2\"><audio src=\"a.mp3\"/><audio src=\"b.mp3\" repeatCount=\"3.5\"/></seq></body></smil>";
    final SmilProvider smilProvider = new SmilProvider();

    Playlist playlist = smilProvider.readFrom(new ByteArrayInputStream(smil.getBytes(StandardCharsets.UTF_8))).toPlaylist();
    for (int round = 0; round < 2; round++) {
      // A single sequence is merged with the root sequence, which takes its repeat count
      final Sequence sequence = playlist.getRootSequence();
      assertEquals(2.0f, sequence.getRepeatCount(), "Repeat count of the sequence, round " + round);
      assertEquals(Arrays.asList("a.mp3", "b.mp3"), sources(sequence));
      assertEquals(3.5f, sequence.getComponents().get(1).getRepeatCount(), "Repeat count of the media, round " + round);

      final ByteArrayOutputStream out = new ByteArrayOutputStream();
      smilProvider.toSpecificPlaylist(playlist).writeTo(out);
      playlist = smilProvider.readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist();
    }
  }

  @Test
  @DisplayName("An indefinite repeat count is written as \"indefinite\"")
  public void writeIndefiniteRepeatCount() throws IOException {
    final Playlist playlist = new Playlist();
    final Sequence sequence = new Sequence();
    sequence.setRepeatCount(-1.0f);
    sequence.addComponent(new Media(new Content("a.mp3")));
    sequence.addComponent(new Media(new Content("b.mp3")));
    playlist.getRootSequence().addComponent(sequence);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    new SmilProvider().toSpecificPlaylist(playlist).writeTo(out);

    final String written = new String(out.toByteArray(), StandardCharsets.UTF_8);
    assertTrue(written.contains("repeatCount=\"indefinite\""), written);
    assertFalse(written.contains("-1"), written);
  }

  @Test
  @DisplayName("A media or sequence which is not played is left out when writing")
  public void skipNotPlayedWhenWriting() throws IOException {
    final Playlist playlist = new Playlist();
    playlist.getRootSequence().addComponent(new Media(new Content("played.mp3")));
    final Media notPlayed = new Media(new Content("not-played.mp3"));
    notPlayed.setRepeatCount(0.0f);
    playlist.getRootSequence().addComponent(notPlayed);
    final Sequence sequence = new Sequence();
    sequence.setRepeatCount(Float.NaN);
    sequence.addComponent(new Media(new Content("in-sequence.mp3")));
    playlist.getRootSequence().addComponent(sequence);
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    new SmilProvider().toSpecificPlaylist(playlist).writeTo(out);

    final String written = new String(out.toByteArray(), StandardCharsets.UTF_8);
    assertTrue(written.contains("played.mp3"), written);
    assertFalse(written.contains("not-played.mp3"), written);
    assertFalse(written.contains("in-sequence.mp3"), written);
    assertFalse(written.contains(RepeatValueXmlAdapter.indefinite), written);
  }

  @Test
  @DisplayName("A repeat count which SMIL cannot hold is not written as \"indefinite\"")
  public void marshalRepeatCount() {
    final RepeatValueXmlAdapter adapter = new RepeatValueXmlAdapter();

    assertEquals("2.0", adapter.marshal(2.0f));
    assertEquals(RepeatValueXmlAdapter.indefinite, adapter.marshal(-1.0f));
    assertEquals(RepeatValueXmlAdapter.indefinite, adapter.marshal(Float.POSITIVE_INFINITY));
    assertThrows(IllegalArgumentException.class, () -> adapter.marshal(0.0f));
    assertThrows(IllegalArgumentException.class, () -> adapter.marshal(Float.NaN));
  }

  @Test
  @DisplayName("Media and nested sequences are read and written in the order in which they are played")
  public void keepOrderOfMediaAndSequences() throws IOException {
    final String smil = "<smil><body><seq>"
      + "<audio src=\"a.mp3\"/>"
      + "<seq repeatCount=\"2\"><audio src=\"b.mp3\"/><audio src=\"c.mp3\"/></seq>"
      + "<audio src=\"d.mp3\"/>"
      + "<par><audio src=\"e.mp3\"/><img src=\"e.jpg\"/></par>"
      + "<audio src=\"f.mp3\"/>"
      + "</seq></body></smil>";
    final List<String> expected = Arrays.asList("a.mp3", "[b.mp3, c.mp3]", "d.mp3", "[e.mp3, e.jpg]", "f.mp3");
    final SmilProvider provider = new SmilProvider();

    final Playlist playlist = provider.readFrom(new ByteArrayInputStream(smil.getBytes(StandardCharsets.UTF_8))).toPlaylist();
    assertEquals(expected, describe(playlist.getRootSequence()), "Components read");

    final ByteArrayOutputStream out = new ByteArrayOutputStream();
    provider.toSpecificPlaylist(playlist).writeTo(out);
    final Playlist readBack = provider.readFrom(new ByteArrayInputStream(out.toByteArray())).toPlaylist();
    assertEquals(expected, describe(readBack.getRootSequence()), "Components read back");
  }

  private static List<String> describe(final AbstractTimeContainer container) {
    return container.getComponents().stream()
      .map(component -> component instanceof AbstractTimeContainer
        ? describe((AbstractTimeContainer) component).toString()
        : ((Media) component).getSource().toString())
      .collect(Collectors.toList());
  }

  @Test
  @DisplayName("A media element without source is left out")
  public void skipMediaWithoutSource() throws IOException {
    final String smil = "<smil><body><seq><audio/><audio src=\"a.mp3\"/></seq></body></smil>";

    final Playlist playlist = new SmilProvider().readFrom(new ByteArrayInputStream(smil.getBytes(StandardCharsets.UTF_8))).toPlaylist();

    assertEquals(Collections.singletonList("a.mp3"), sources(playlist.getRootSequence()));
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("A playlist which cannot be a list of entries is not converted to M3U")
  @ValueSource(strings = {
    "<seq repeatCount=\"indefinite\"><audio src=\"a.mp3\" repeatCount=\"indefinite\"/></seq>",
    "<seq><audio src=\"a.mp3\" repeatCount=\"4294967296\"/></seq>",
    "<seq><audio src=\"a.mp3\"/><par><audio src=\"b.mp3\"/><audio src=\"c.mp3\"/></par></seq>"})
  public void doNotConvertToListOfEntries(final String body) throws IOException {
    final String smil = "<smil><body>" + body + "</body></smil>";
    final Playlist playlist = new SmilProvider().readFrom(new ByteArrayInputStream(smil.getBytes(StandardCharsets.UTF_8))).toPlaylist();

    final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
      () -> SpecificPlaylistFactory.getInstance().findProviderById("m3u").toSpecificPlaylist(playlist));

    assertTrue(exception.getMessage().contains("The M3U playlist format does not support"), exception.getMessage());
  }

  @ParameterizedTest(name = "{0}")
  @DisplayName("An invalid repeat count is rejected")
  @ValueSource(strings = {"0", "-2", "many", "NaN", "Infinity"})
  public void rejectInvalidRepeatCount(final String repeatCount) {
    assertThrows(IllegalArgumentException.class, () -> new RepeatValueXmlAdapter().unmarshal(repeatCount));
  }

  private static List<String> sources(final AbstractTimeContainer container) {
    return container.getComponents().stream()
      .map(component -> ((Media) component).getSource().toString())
      .collect(Collectors.toList());
  }

  @Test
  @DisplayName("Read SMIL video playlist file")
  public void readVideoSmilPlaylist() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("smil/test06.smil");
    assertNotNull(playlist, "playlist");
    assertEquals(1, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "myvideo.flv");
  }

  @Test
  @DisplayName("Read SMIL 2.0 playlist qualified XML")
  public void readQualifiedSmil20Playlist() throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom("smil/smil-2.0-example.smil");
    assertNotNull(playlist, "playlist");
    assertEquals(4, playlist.getRootSequence().getComponents().size());
    TestUtil.checkPlaylistItemSource(playlist, 0, "http://storage/ads/origin/origin08_x264.mp4");
    TestUtil.checkPlaylistItemSource(playlist, 1, "http://storage/main/sintel/sintel_dref.mp4");
    TestUtil.checkPlaylistItemSource(playlist, 2, "http://storage/ads/capture/capture10_x264.mp4");
    TestUtil.checkPlaylistItemSource(playlist, 3, "http://storage/main/sintel/sintel_dref.mp4");
  }

  @Test
  @DisplayName("Write to SMIL playlist file")
  public void writeSmil() throws IOException {
    writeSmil("asx/test01.asx");
  }

  private static void writeSmil(String testFile) throws IOException {
    Playlist playlist = TestUtil.readPlaylistFrom(testFile);
    final SmilProvider smilProvider = new SmilProvider();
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
}
