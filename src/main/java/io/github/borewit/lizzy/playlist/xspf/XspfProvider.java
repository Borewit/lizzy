/*
 * Copyright (c) 2008, Christophe Delory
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
package io.github.borewit.lizzy.playlist.xspf;

import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.playlist.xml.xspf.XspfPlaylist;
import io.github.borewit.lizzy.playlist.xml.xspf.XspfTrack;
import io.github.borewit.lizzy.playlist.xml.xspf.XspfTrackList;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.util.List;

/**
 * XML Shareable Playlist Format (XSPF), pronounced spiff, is an XML-based playlist format for digital media, sponsored by the Xiph.Org Foundation.
 * Lucas Gonze of Yahoo.com/Webjay.org originated the format in 2004.
 * XSPF is a data format for sharing the kind of playlist that can be played on a personal computer or portable device.
 * In the same way that any user on any computer can open any web page, XSPF is intended to provide portability for playlists.
 *
 * @author Christophe Delory
 * @version $Revision: 91 $
 */
public class XspfProvider extends JaxbPlaylistProvider<XspfPlaylist> {
  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".xspf"},
        new String[]{"application/xspf+xml"},
        new PlayerSupport[]
          {
            new PlayerSupport(PlayerSupport.Player.VLC_MEDIA_PLAYER, true, null),
          },
        "XML Shareable Playlist Format (XSPF)"),
    };

  public XspfProvider() {
    super(XspfPlaylist.class);
  }

  @Override
  public String getId() {
    return "xspf";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    try {
      final JAXBElement<XspfPlaylist> xspfPlaylist = this.unmarshal(inputStream);
      String rootElementName = xspfPlaylist.getName().getLocalPart();
      return rootElementName != null && rootElementName.equals("playlist") ?
        new XspfPlaylistAdapter(this, xspfPlaylist.getValue()) : null;
    } catch (JAXBException | XMLStreamException exception) {
      throw new IOException(exception);
    }
  }

  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) throws IOException {
    XspfTrackList xspfTrackList = new XspfTrackList();
    PlaylistFlattener.forEachContent(playlist, "XSPF", content -> addToPlaylist(xspfTrackList.getTrack(), content));
    XspfPlaylist xspfPlaylist = new XspfPlaylist();
    xspfPlaylist.setTrackList(xspfTrackList);

    return new XspfPlaylistAdapter(this, xspfPlaylist);
  }

  /**
   * Adds one entry for the specified content to the input track list.
   *
   * @param xspfTrackList the parent playlist. Shall not be <code>null</code>.
   * @param content       the content of the entry to add. Shall not be <code>null</code>.
   */
  private void addToPlaylist(List<XspfTrack> xspfTrackList, final Content content) {
    final XspfTrack track = new XspfTrack();
    track.getLocation().add(content.toString());

    if (content.getDuration() > 0L) {
      track.setDuration(BigInteger.valueOf(content.getDuration()));
    }
    xspfTrackList.add(track);
  }
}
