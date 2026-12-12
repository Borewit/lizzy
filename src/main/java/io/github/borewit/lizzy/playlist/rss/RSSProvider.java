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
package io.github.borewit.lizzy.playlist.rss;

import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.playlist.internal.ProjectInfo;
import io.github.borewit.lizzy.xml.Version;
import io.github.borewit.lizzy.playlist.xml.rss20.Channel;
import io.github.borewit.lizzy.playlist.xml.rss20.Enclosure;
import io.github.borewit.lizzy.playlist.xml.rss20.Item;
import io.github.borewit.lizzy.playlist.xml.rss20.Rss;
import io.github.borewit.lizzy.playlist.xml.rss20.media.MediaContent;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;

import javax.xml.stream.XMLStreamException;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.util.Date;

/**
 * The RSS (XML) playlist provider.
 *
 * @author Christophe Delory
 * @version $Revision: 92 $
 */
public class RSSProvider extends JaxbPlaylistProvider<Rss> {
  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".rss", ".xml"},
        new String[]{"application/rss+xml"},
        new PlayerSupport[]
          {
          },
        "RSS Document"),
    };

  /**
   * Specifies that the output RSS shall make use of the RSS Media extension (and not of the default enclosure capability).
   */
  private boolean _useRSSMedia = false;

  public RSSProvider() {
    super(Rss.class);
  }

  @Override
  public String getId() {
    return "rss";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    try {
      final JAXBElement<Rss> rssJAXBElement = this.unmarshal(inputStream);
      String rootElementName = rssJAXBElement.getName().getLocalPart();

      return rootElementName != null && rootElementName.equalsIgnoreCase("RSS") ?
        new RSSPlaylist(this, rssJAXBElement.getValue()) : null;
    } catch (JAXBException | XMLStreamException exception) {
      throw new IOException(exception);
    }
  }

  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) throws IOException {
    final Rss rss = new Rss();

    final Channel channel = new Channel();
    rss.setChannel(channel);

    channel.setTitle("Lizzy v" + Version.CURRENT + " RSS playlist");
    channel.setDescription("A list of media contents");
    channel.setLink(ProjectInfo.URL); // A link is required
    channel.setLanguage("en");
    final String rfc822date = RFC822.toString(new Date());
    channel.setPubDate(rfc822date);
    channel.setLastBuildDate(rfc822date);
    channel.setGenerator("Lizzy v" + Version.CURRENT);

    PlaylistFlattener.forEachContent(playlist, "RSS", content -> addToPlaylist(channel, content));

    return new RSSPlaylist(this, rss);
  }

  /**
   * Adds one entry for the specified content to the input RSS channel.
   *
   * @param channel   the parent RSS channel. Shall not be <code>null</code>.
   * @param content   the content of the entry to add. Shall not be <code>null</code>.
   * @throws NullPointerException if <code>channel</code> is <code>null</code>.
   * @throws NullPointerException if <code>content</code> is <code>null</code>.
   */
  @SuppressWarnings("PMD.AvoidInstantiatingObjectsInLoops")
  private void addToPlaylist(final Channel channel, final Content content) {
    final Item item = new Item();
    String url;

    if (_useRSSMedia) {
      final MediaContent mediaContent = new MediaContent();
      try {
        mediaContent.setUrl(content.getURL().toString()); // May throw SecurityException, URISyntaxException.
      } catch (MalformedURLException e) {
        throw new RuntimeException(e);
      }
      url = mediaContent.getUrl();
      if (content.getLength() >= 0L) {
        mediaContent.setFileSize(content.getLength());
      }
      mediaContent.setType(content.getType());
      mediaContent.setIsDefault(true);

      if (content.getDuration() >= 0L) {
        mediaContent.setDuration((content.getDuration() + 999L) / 1000L);
      }

      if (content.getWidth() >= 0) {
        mediaContent.setWidth(content.getWidth());
      }

      if (content.getHeight() >= 0) {
        mediaContent.setHeight(content.getHeight());
      }

      item.getContent().add(mediaContent);
    } else {
      final Enclosure enclosure = new Enclosure();
      try {
        enclosure.setUrl(content.getURI().toString()); // May throw SecurityException, URISyntaxException.
      } catch (URISyntaxException e) {
        throw new RuntimeException(e);
      }
      url = enclosure.getUrl();
      // The length is required: 0 if it is not known
      enclosure.setLength(Math.max(0L, content.getLength()));

      if (content.getType() != null) {
        enclosure.setType(content.getType());
      }

      item.setEnclosure(enclosure);
    }

    item.setTitle(url);

    channel.getItem().add(item);
  }

  /**
   * Specifies that the output RSS shall make use of the RSS Media extension, or not.
   * The default case is to use the enclosure capability of standard RSS.
   *
   * @param useRSSMedia the associated boolean.
   * @see #toSpecificPlaylist
   */
  public void setUseRSSMedia(final boolean useRSSMedia) {
    _useRSSMedia = useRSSMedia;
  }
}
