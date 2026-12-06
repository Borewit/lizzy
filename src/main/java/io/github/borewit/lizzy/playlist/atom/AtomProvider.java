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
package io.github.borewit.lizzy.playlist.atom;

import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.playlist.internal.ProjectInfo;
import io.github.borewit.lizzy.xml.Version;
import io.github.borewit.lizzy.playlist.xml.atom.*;
import jakarta.xml.bind.JAXBElement;
import jakarta.xml.bind.JAXBException;

import javax.xml.datatype.DatatypeConfigurationException;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.stream.XMLStreamException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.TimeZone;

/**
 * The Atom playlist provider.
 *
 * @author Christophe Delory
 */
public class AtomProvider extends JaxbPlaylistProvider<FeedType> {
  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".atom", ".xml"},
        new String[]{"application/atom+xml"},
        new PlayerSupport[]
          {
          },
        "Atom Document"),
    };

  public AtomProvider() {
    super(FeedType.class);
  }

  @Override
  public String getId() {
    return "atom";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  public SpecificPlaylist readFrom(final InputStream inputStream) throws IOException {
    try {
      final JAXBElement<FeedType> feed = this.unmarshal(inputStream);
      String rootElementName = feed.getName().getLocalPart();

      return rootElementName != null && rootElementName.equalsIgnoreCase("Feed") ?
        new AtomPlaylist(this, feed.getValue()) : null;
    } catch (JAXBException | XMLStreamException exception) {
      throw new IOException(exception);
    }
  }


  @Override
  public SpecificPlaylist toSpecificPlaylist(final Playlist playlist) {
    final FeedType feed = new FeedType();

    feed.setTitle(toAtomText("Lizzy v" + Version.CURRENT + " Atom playlist"));
    feed.setUpdated(toAtomDate(new Date()));

    final Id id = new Id();
    final StringBuilder sb = new StringBuilder();
    sb.append("urn:uuid:");
    final String tmpId = Integer.toHexString(System.identityHashCode(feed));
    for (int i = tmpId.length(); i < 8; i++) {
      sb.append('0');
    }
    sb.append(tmpId);
    sb.append("-d399-11d9-b93C-0003939e0af6");
    id.setContent(sb.toString());
    feed.setId(id);

    final Generator generator = new Generator();
    generator.setContent("Lizzy");
    generator.setVersion(Version.CURRENT.toString());
    generator.setUri(ProjectInfo.URL);
    feed.setGenerator(generator);


    PlaylistFlattener.forEachContent(playlist, "Atom", content -> addToPlaylist(feed, content));

    return new AtomPlaylist(this, feed);
  }

  private static AtomTextConstruct toAtomText(String title) {
    AtomTextConstruct atomTextConstruct = new AtomTextConstruct();
    atomTextConstruct.setValue(title);
    return atomTextConstruct;
  }

  private static AtomDateConstruct toAtomDate(long time) {
    return toAtomDate(new Date(time));
  }

  private static AtomDateConstruct toAtomDate(Date date) {
    AtomDateConstruct atomDateConstruct = new AtomDateConstruct();
    // In UTC, so the output does not depend on the time zone of the system
    GregorianCalendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
    c.setTime(date);
    try {
      atomDateConstruct.setValue(DatatypeFactory.newInstance().newXMLGregorianCalendar(c));
    } catch (DatatypeConfigurationException e) {
      throw new RuntimeException(e);
    }
    return atomDateConstruct;
  }

  /**
   * Adds one entry for the specified content to the input Atom feed.
   *
   * @param feed      the parent Atom feed. Shall not be <code>null</code>.
   * @param content   the content of the entry to add. Shall not be <code>null</code>.
   * @throws NullPointerException if <code>feed</code> is <code>null</code>.
   * @throws NullPointerException if <code>content</code> is <code>null</code>.
   */
  @SuppressWarnings("PMD.AvoidInstantiatingObjectsInLoops")
  private void addToPlaylist(final FeedType feed, final Content content) {
    final Date now = new Date();
    final EntryType entry = new EntryType();
    final Link link = new Link();
    final URI uri; // May throw SecurityException, URISyntaxException.
    try {
      uri = content.getURI();
    } catch (URISyntaxException e) {
      throw new RuntimeException(e);
    }
    link.setHref(uri.toString());
    link.setRel("enclosure");
    link.setType(content.getType());

    if (content.getLength() >= 0L) {
      link.setLength(content.getLength());
    }

    entry.getLink().add(link);

    final AtomTextConstruct title = new AtomTextConstruct();

    if (uri.getPath() == null) {
      title.setValue(content.toString());
    } else {
      final File path = new File(uri.getPath());
      title.setValue(path.getName());
    }

    entry.setTitle(title);

    AtomDateConstruct atomDate = toAtomDate(now);

    if (content.getLastModified() > 0L) {
      entry.setUpdated(toAtomDate(content.getLastModified()));
    } else {
      entry.setUpdated(atomDate);
    }

    entry.setPublished(atomDate);

    final Id id = new Id();
    final StringBuilder sb = new StringBuilder();
    sb.append("urn:uuid:");
    final String tmpId = Integer.toHexString(System.identityHashCode(entry));
    for (int i = tmpId.length(); i < 8; i++) {
      sb.append('0');
    }
    sb.append(tmpId);
    sb.append("-d399-11d9-b93C-0003939e0af6");
    id.setContent(sb.toString());
    entry.setId(id);

    feed.getEntry().add(entry);
  }
}
