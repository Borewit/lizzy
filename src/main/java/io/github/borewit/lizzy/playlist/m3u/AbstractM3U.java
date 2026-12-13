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
package io.github.borewit.lizzy.playlist.m3u;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A M3U, M4U, or Real Audio Metadata playlist.
 *
 * @author Christophe Delory
 * @version $Revision: 92 $
 */
abstract class AbstractM3U implements SpecificPlaylist {
  /**
   * The provider of this specific playlist.
   */
  private transient SpecificPlaylistProvider _provider = null;

  /**
   * The list of child resources.
   */
  private final List<Resource> _resources = new ArrayList<Resource>();

  /**
   * <code>true</code> if the marshalled playlist must be an Extension M3U, <code>false</code> otherwise.
   */
  private boolean _extensionM3U = false;

  /**
   * The attributes of the #EXTM3U header, as they are in the playlist.
   */
  private String _headerAttributes = null;

  /**
   * The directives and comments which precede the first entry.
   */
  private final List<String> _headerDirectives = new ArrayList<>();

  /**
   * The directives and comments which follow the last entry.
   */
  private final List<String> _footerDirectives = new ArrayList<>();

  /**
   * The text encoding of this playlist, <code>null</code> to use the default text encoding of the playlist type.
   */
  private Charset _textEncoding = null;

  /**
   * <code>true</code> if the marshalled playlist starts with a byte order mark.
   */
  private boolean _byteOrderMark = false;

  /**
   * <code>true</code> to marshal the playlist as UTF-8, if it cannot be represented in its text encoding.
   */
  private boolean _utf8Fallback = false;

  private static final char BYTE_ORDER_MARK = '\uFEFF';

  public void setProvider(final SpecificPlaylistProvider provider) {
    _provider = provider;
  }

  @Override
  public SpecificPlaylistProvider getProvider() {
    return _provider;
  }

  /**
   * Writes this playlist.
   * Resources without a location are left out.
   * The text encoding of the playlist is never changed to make it fit: nothing is written if the playlist cannot be encoded.
   *
   * @param out             the output stream to write to.
   * @param defaultEncoding the text encoding to use if none has been set on this playlist.
   * @throws UnmappableTextException if an entry cannot be represented in the text encoding, and the UTF-8 fallback is not enabled,
   *                                 or if an entry cannot be represented in UTF-8 either, like an unpaired surrogate.
   * @throws AmbiguousTextException  if the playlist would be read back as other text, because it has no byte order mark
   *                                 and its bytes are valid in the text encoding which is detected when reading.
   * @throws IOException             if any I/O error occurs.
   */
  protected void writeTo(final OutputStream out, final Charset defaultEncoding) throws IOException {
    Charset encoding = _textEncoding == null ? defaultEncoding : _textEncoding;

    String text = serialize(encoding);
    String unmappable = findUnmappableText(text, encoding);
    if (unmappable != null && _utf8Fallback && !isUnicode(encoding)) {
      // Text like an unpaired surrogate cannot be represented in UTF-8 either
      final String utf8Text = serialize(StandardCharsets.UTF_8, true);
      unmappable = findUnmappableText(utf8Text, StandardCharsets.UTF_8);
      if (unmappable == null) {
        encoding = StandardCharsets.UTF_8;
        text = utf8Text;
        _textEncoding = encoding;
        _byteOrderMark = true;
      }
    }
    if (unmappable != null) {
      throw new UnmappableTextException(unmappable, encoding);
    }

    final byte[] bytes = text.getBytes(withoutOwnByteOrderMark(encoding));
    if (!(_byteOrderMark && isUnicode(encoding))) {
      // Without byte order mark the text encoding is detected when the playlist is read
      final Charset mark = AbstractM3UProvider.findByteOrderMark(bytes);
      if (mark != null) {
        // The first bytes of the first line would be taken for a byte order mark, and left out
        throw new AmbiguousTextException(text.split("\\R", 2)[0], encoding, mark);
      }
      final Charset detected = AbstractM3UProvider.detectTextEncoding(bytes, defaultEncoding);
      if (!new String(bytes, detected).equals(text)) {
        throw new AmbiguousTextException(findAmbiguousText(text, withoutOwnByteOrderMark(encoding), detected), encoding, detected);
      }
    }

    out.write(bytes); // Throws NullPointerException if out is null. May throw IOException.
    out.flush(); // May throw IOException.
  }

  /**
   * Searches for the first entry of this playlist which is read back as other text.
   *
   * @param text     the complete text of this playlist, as it will be written.
   * @param encoding the text encoding the playlist is written in.
   * @param detected the text encoding the playlist would be read back in.
   * @return the location or the name of that entry, the complete text if there is none.
   */
  private String findAmbiguousText(final String text, final Charset encoding, final Charset detected) {
    for (Resource resource : _resources) {
      if (resource.getLocation() == null) {
        continue;
      }
      if (!isReadBack(resource.getLocation(), encoding, detected)) {
        return resource.getLocation();
      }
      if (_extensionM3U && resource.getName() != null && !isReadBack(resource.getName(), encoding, detected)) {
        return resource.getName();
      }
    }
    return text;
  }

  private static boolean isReadBack(final String text, final Charset encoding, final Charset detected) {
    return new String(text.getBytes(encoding), detected).equals(text);
  }

  private String serialize(final Charset encoding) {
    return serialize(encoding, _byteOrderMark);
  }

  /**
   * Builds the text of this playlist.
   *
   * @param encoding      the text encoding the text will be written in.
   * @param byteOrderMark whether to start with a byte order mark, if the text encoding is a Unicode encoding.
   * @return the text of this playlist.
   */
  private String serialize(final Charset encoding, final boolean byteOrderMark) {
    final String lineSeparator = System.lineSeparator();
    final StringBuilder sb = new StringBuilder();

    if (byteOrderMark && isUnicode(encoding)) {
      sb.append(BYTE_ORDER_MARK);
    }

    if (_extensionM3U) {
      sb.append("#EXTM3U");
      if (_headerAttributes != null) {
        sb.append(' ').append(_headerAttributes);
      }
      sb.append(lineSeparator);
    }

    appendDirectives(sb, _headerDirectives, lineSeparator);

    for (Resource resource : _resources) {
      if (resource.getLocation() == null) {
        // A resource without location is not an entry: it is left out, like in toPlaylist()
        continue;
      }

      // An entry of which neither the title, the length nor an attribute is known, has no directive
      if (_extensionM3U && (resource.getName() != null || resource.getLength() >= 0L || resource.getAttributes() != null)) {
        sb.append("#EXTINF:").append(resource.getLength());
        if (resource.getAttributes() != null) {
          sb.append(' ').append(resource.getAttributes());
        }
        sb.append(',');
        sb.append(resource.getName() == null ? resource.getLocation() : resource.getName());
        sb.append(lineSeparator);
      }

      appendDirectives(sb, resource.getDirectives(), lineSeparator);

      sb.append(resource.getLocation()).append(lineSeparator);
    }

    appendDirectives(sb, _footerDirectives, lineSeparator);

    return sb.toString();
  }

  /**
   * Appends directives and comments, one per line.
   * A line which does not start with <code>#</code> would be read back as an entry, so it is written as a comment.
   */
  private static void appendDirectives(final StringBuilder sb, final List<String> directives, final String lineSeparator) {
    for (String directive : directives) {
      if (directive == null) {
        continue;
      }
      for (String line : directive.split("\\R")) {
        final String trimmed = line.trim();
        if (trimmed.isEmpty()) {
          continue;
        }
        if (trimmed.charAt(0) != '#') {
          sb.append('#');
        }
        sb.append(trimmed).append(lineSeparator);
      }
    }
  }

  /**
   * Searches for the first text of this playlist which cannot be represented in the given text encoding.
   *
   * @param text     the complete text of this playlist, as it will be written.
   * @param encoding a text encoding.
   * @return the text which cannot be encoded, <code>null</code> if everything can be encoded.
   */
  private String findUnmappableText(final String text, final Charset encoding) {
    final CharsetEncoder encoder = withoutOwnByteOrderMark(encoding).newEncoder();

    for (Resource resource : _resources) {
      if (resource.getLocation() == null) {
        continue;
      }
      if (!encoder.canEncode(resource.getLocation())) {
        return resource.getLocation();
      }
      if (_extensionM3U && resource.getName() != null && !encoder.canEncode(resource.getName())) {
        return resource.getName();
      }
    }

    // The text encoding may not be able to represent the playlist syntax itself, like the line separator
    return encoder.canEncode(text) ? null : text;
  }

  private static boolean isUnicode(final Charset encoding) {
    return encoding.name().toUpperCase(Locale.ROOT).contains("UTF-");
  }

  /**
   * Some Unicode encoders write a byte order mark themselves.
   * These are replaced with the encoding which writes the same bytes without it,
   * so the byte order mark is only written when asked for, and only once.
   *
   * @param encoding a text encoding.
   * @return the text encoding to encode with.
   */
  private static Charset withoutOwnByteOrderMark(final Charset encoding) {
    switch (encoding.name().toUpperCase(Locale.ROOT)) {
      case "UTF-16":
        return StandardCharsets.UTF_16BE;
      case "X-UTF-16LE-BOM":
        return StandardCharsets.UTF_16LE;
      case "X-UTF-32BE-BOM":
        return Charset.forName("UTF-32BE");
      case "X-UTF-32LE-BOM":
        return Charset.forName("UTF-32LE");
      default:
        return encoding;
    }
  }

  @Override
  public Playlist toPlaylist() {
    final Playlist ret = new Playlist();

    for (Resource resource : _resources) {
      if (resource.getLocation() != null) {
        final Media media = new Media(); // NOPMD Avoid instantiating new objects inside loops
        final Content content = new Content(resource.getLocation()); // NOPMD Avoid instantiating new objects inside loops
        media.setSource(content);
        content.setDuration(resource.getLength() * 1000L);
        ret.getRootSequence().addComponent(media);
      }
    }

    ret.normalize();

    return ret;
  }

  /**
   * Specifies if the marshalled playlist must have the Extension M3U format or not.
   * An Extension M3U starts with the <code>#EXTM3U</code> header,
   * and has an <code>#EXTINF</code> directive for each entry of which the title or the length is known.
   *
   * @param extensionM3U <code>true</code> if the marshalled playlist must be an Extension M3U, <code>false</code> otherwise.
   * @see #isExtensionM3U
   */
  public void setExtensionM3U(final boolean extensionM3U) {
    _extensionM3U = extensionM3U;
  }

  /**
   * Specifies if the marshalled playlist must have the Extension M3U format or not.
   * Defaults to <code>false</code>, and is <code>true</code> for a playlist which was read as an Extension M3U.
   *
   * @return <code>true</code> if the marshalled playlist must be an Extension M3U, <code>false</code> otherwise.
   * @see #setExtensionM3U
   */
  public boolean isExtensionM3U() {
    return _extensionM3U;
  }

  /**
   * Returns the text encoding of this playlist.
   * A playlist which has been read, has the text encoding it has been read with.
   *
   * @return a text encoding, <code>null</code> if the default text encoding of the playlist type is used.
   * @see #setTextEncoding
   */
  public Charset getTextEncoding() {
    return _textEncoding;
  }

  /**
   * Specifies the text encoding the playlist is marshalled with.
   *
   * @param textEncoding a text encoding, <code>null</code> to use the default text encoding of the playlist type.
   * @throws IllegalArgumentException if the text encoding can only be used for reading, like <code>ISO-2022-CN</code>.
   * @see #getTextEncoding
   */
  public void setTextEncoding(final Charset textEncoding) {
    if (textEncoding != null && !textEncoding.canEncode()) {
      throw new IllegalArgumentException("Text encoding " + textEncoding.name() + " cannot be used for writing");
    }
    _textEncoding = textEncoding;
  }

  /**
   * Specifies if the marshalled playlist starts with a byte order mark.
   * Only applies to the Unicode text encodings.
   *
   * @param byteOrderMark <code>true</code> to start the marshalled playlist with a byte order mark.
   * @see #hasByteOrderMark
   */
  public void setByteOrderMark(final boolean byteOrderMark) {
    _byteOrderMark = byteOrderMark;
  }

  /**
   * Specifies if the marshalled playlist starts with a byte order mark.
   * Defaults to <code>false</code>, a playlist which has been read with a byte order mark, keeps it.
   *
   * @return <code>true</code> if the marshalled playlist starts with a byte order mark.
   * @see #setByteOrderMark
   */
  public boolean hasByteOrderMark() {
    return _byteOrderMark;
  }

  /**
   * Specifies what to do when the playlist cannot be represented in its text encoding.
   *
   * @param utf8Fallback <code>true</code> to marshal the playlist as UTF-8 with a byte order mark in that case,
   *                     <code>false</code> to fail with an {@link UnmappableTextException}.
   * @see #isUtf8Fallback
   * @deprecated the fallback changes the text encoding of the whole playlist without being asked to,
   * which damages the entries of a playlist read in another text encoding than the one it is in.
   * Catch the {@link UnmappableTextException} instead, and write the playlist as M3U8, which is always UTF-8.
   */
  @Deprecated
  public void setUtf8Fallback(final boolean utf8Fallback) {
    _utf8Fallback = utf8Fallback;
  }

  /**
   * Specifies what to do when the playlist cannot be represented in its text encoding.
   * Defaults to <code>false</code>.
   *
   * @return <code>true</code> if the playlist is marshalled as UTF-8 with a byte order mark in that case,
   * <code>false</code> if marshalling fails with an {@link UnmappableTextException}.
   * @see #setUtf8Fallback
   * @deprecated the fallback changes the text encoding of the whole playlist without being asked to, see <code>setUtf8Fallback</code>.
   */
  @Deprecated
  public boolean isUtf8Fallback() {
    return _utf8Fallback;
  }

  /**
   * Returns the attributes of the <code>#EXTM3U</code> header, like <code>url-tvg="http://example.com/guide.xml"</code> in an IPTV playlist.
   * They are only written for an Extension M3U.
   *
   * @return the attributes, as they are in the playlist. May be <code>null</code>.
   * @see #setHeaderAttributes
   */
  public String getHeaderAttributes() {
    return _headerAttributes;
  }

  /**
   * Initializes the attributes of the <code>#EXTM3U</code> header.
   *
   * @param headerAttributes the attributes, as they are written in the playlist. May be <code>null</code>.
   * @throws IllegalArgumentException if the attributes hold a line break.
   * @see #getHeaderAttributes
   */
  public void setHeaderAttributes(final String headerAttributes) {
    final String trimmed = headerAttributes == null ? "" : headerAttributes.trim();
    if (trimmed.indexOf('\n') >= 0 || trimmed.indexOf('\r') >= 0) {
      throw new IllegalArgumentException("Attributes with a line break");
    }
    _headerAttributes = trimmed.isEmpty() ? null : trimmed;
  }

  /**
   * Returns the directives and comments which precede the first entry, like <code>#PLAYLIST:Favourites</code>.
   * They are written back as they are, behind the <code>#EXTM3U</code> header.
   *
   * @return a list of lines starting with <code>#</code>. May be empty but not <code>null</code>.
   */
  public List<String> getHeaderDirectives() {
    return _headerDirectives;
  }

  /**
   * Returns the directives and comments which follow the last entry, like <code>#EXT-X-ENDLIST</code>.
   * They are written back as they are, at the end of the playlist.
   *
   * @return a list of lines starting with <code>#</code>. May be empty but not <code>null</code>.
   */
  public List<String> getFooterDirectives() {
    return _footerDirectives;
  }

  /**
   * Returns the list of playlist resources.
   *
   * @return a list of child resources. May be empty but not <code>null</code>.
   */
  public List<Resource> getResources() {
    return _resources;
  }
}
