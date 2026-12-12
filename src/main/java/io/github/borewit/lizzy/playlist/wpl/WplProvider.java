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
package io.github.borewit.lizzy.playlist.wpl;

import io.github.borewit.lizzy.content.type.ContentType;
import io.github.borewit.lizzy.player.PlayerSupport;
import io.github.borewit.lizzy.playlist.smil20.SmilProvider;
import io.github.borewit.lizzy.playlist.xml.smil20.SmilMedia;
import io.github.borewit.lizzy.playlist.xml.smil20.SmilReference;
import jakarta.xml.bind.JAXBException;
import jakarta.xml.bind.Marshaller;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * WPL (Windows Media Player Playlist) is a proprietary XML file format used in Microsoft Windows Media Player versions 9-11.
 *
 * @author Christophe Delory
 * @version $Revision: 91 $
 */
public class WplProvider extends SmilProvider {
  private static final String PROCESSING_INSTRUCTION = "<?wpl version=\"1.0\"?>";

  /**
   * A list of compatible content types.
   */
  private static final ContentType[] FILETYPES =
    {
      new ContentType(new String[]{".wpl"},
        new String[]{"application/vnd.ms-wpl"},
        new PlayerSupport[]
          {
            new PlayerSupport(PlayerSupport.Player.WINAMP, false, null),
            new PlayerSupport(PlayerSupport.Player.WINDOWS_MEDIA_PLAYER, true, null),
          },
        "Windows Media Player Playlist (WPL)"),
    };

  @Override
  public String getId() {
    return "wpl";
  }

  @Override
  public ContentType[] getContentTypes() {
    return FILETYPES.clone();
  }

  @Override
  protected SmilReference createReference() {
    return new SmilMedia();
  }

  /**
   * Writes a playlist as Windows Media Player does:
   * it starts with the processing instruction <code>wpl</code>, has no namespace, and is in UTF-8.
   * Another text encoding, if it has been set, is declared by an XML declaration.
   */
  @Override
  public void writeTo(final Object xmlPlaylist, final OutputStream out) throws IOException {
    final Charset encoding = this.textEncoding;
    final ByteArrayOutputStream xml = new ByteArrayOutputStream();
    try {
      final Marshaller marshaller = makeMarshaller(encoding.name());
      marshaller.setProperty(Marshaller.JAXB_FRAGMENT, true); // Without XML declaration
      // Not to a writer: a character which is not in the text encoding has to be escaped
      marshaller.marshal(xmlPlaylist, xml);
    } catch (JAXBException exception) {
      throw new IOException(exception);
    }
    final String declaration = StandardCharsets.UTF_8.equals(encoding) ? "" : "<?xml version=\"1.0\" encoding=\"" + encoding.name() + "\"?>\n";
    // The namespace is declared once, by the root element
    final String smil = new String(xml.toByteArray(), encoding).replaceFirst(" xmlns=\"" + Pattern.quote(smilNamespace) + "\"", "");
    out.write((declaration + PROCESSING_INSTRUCTION + "\n" + smil).getBytes(encoding));
    out.flush();
  }
}
