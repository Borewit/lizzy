/*
 * Copyright (c) 2008-2009, Christophe Delory
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 *   * Redistributions of source code must retain the above copyright
 *     notice, this list of conditions and the following disclaimer.
 *   * Redistributions in binary form must reproduce the above copyright
 *     notice, this list of conditions and the following disclaimer in the
 *     documentation and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY CHRISTOPHE DELORY ``AS IS'' AND ANY
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL CHRISTOPHE DELORY BE LIABLE FOR ANY
 * DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package io.github.borewit.lizzy.playlist.rmp;

import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.xml.Version;
import io.github.borewit.lizzy.playlist.xml.rmp.RmpPackage;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The Real Metadata Package playlist file.
 *
 * @author Borewit
 * @author Christophe Delory
 * @since 0.3.0
 */
public class RmpProvider extends JaxbPlaylistProvider<RmpPackage> {
  public static Charset TextEncoding = StandardCharsets.US_ASCII;

  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".rmp"},
        new String[]{"application/vnd.rn-rn_music_package"},
        new PlayerSupport[]
          {
            new PlayerSupport(PlayerSupport.Player.REALPLAYER, true, null),
          },
        "Real Metadata Package (RMP)"),
    };

  public RmpProvider() {
    super(RmpPackage.class);
    this.setTextEncoding(TextEncoding);
  }

  @Override
  public String getId() {
    return "rmp";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    try {
      final JAXBElement<RmpPackage> rmp = this.unmarshal(inputStream);
      String rootElementName = rmp.getName().getLocalPart();

      return rootElementName != null && rootElementName.equalsIgnoreCase("PACKAGE") ?
        new RmpPlaylistAdapter(this, rmp.getValue()) : null;

    } catch (JAXBException | XMLStreamException exception) {
      throw new IOException(exception);
    }

  }

  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) throws IOException {
    final RmpPackage rmpPackage = new RmpPackage();

    rmpPackage.setTITLE("Lizzy v" + Version.CURRENT + " RMP playlist");
    rmpPackage.setACTION("import,replace");
    rmpPackage.setTARGET(Integer.toString(System.identityHashCode(rmpPackage)));

    RmpPackage.TRACKLIST tracklist = new RmpPackage.TRACKLIST();
    tracklist.setLISTID(Integer.toString(System.identityHashCode(rmpPackage.getTRACKLIST())));
    rmpPackage.setTRACKLIST(tracklist);

    final RmpPackage.PROVIDER provider = new RmpPackage.PROVIDER();
    provider.setAUTHOR("Christophe Delory");
    provider.setNAME("Lizzy v" + Version.CURRENT);
    provider.setURL("http://sourceforge.net/projects/lizzy/");
    provider.setCOPYRIGHT("Copyright (c) 2008-2009, Christophe Delory");
    provider.setCONTACT("cdelory@users.sourceforge.net");
    rmpPackage.setPROVIDER(provider);

    // TODO setSignature()?

    PlaylistFlattener.forEachContent(playlist, "RMP", content -> addToPlaylist(tracklist.getTRACK(), content));

    return new RmpPlaylistAdapter(this, rmpPackage);
  }

  /**
   * Adds one entry for the specified content to the input track list.
   *
   * @param trackList the parent track list. Shall not be <code>null</code>.
   * @param content   the content of the entry to add. Shall not be <code>null</code>.
   */
  private void addToPlaylist(final List<RmpPackage.TRACKLIST.TRACK> trackList, final Content content) {
    final RmpPackage.TRACKLIST.TRACK track = new RmpPackage.TRACKLIST.TRACK();
    track.setTRACKID(Integer.toString(System.identityHashCode(track))); // FIXME Why not content as id?
    track.setTITLE(content.toString());
    track.setFILENAME(content.toString());

    if (content.getLength() >= 0L) {
      track.setSIZE(content.getLength()); // Shall not throw IllegalArgumentException.
    }

    if (content.getDuration() >= 0L) {
      track.setDURATION((int) (content.getDuration() / 1000L)); // Shall not throw IllegalArgumentException.
    }

    // TODO setFormat()?

    trackList.add(track);
  }
}
