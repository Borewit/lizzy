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
import io.github.borewit.lizzy.playlist.internal.PlaylistFlattener;
import io.github.borewit.lizzy.playlist.internal.PlaylistTextReader;
import org.apache.commons.io.ByteOrderMark;
import org.apache.commons.io.input.BOMInputStream;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;

import static io.github.borewit.lizzy.playlist.AbstractPlaylistProvider.wrapInBomStream;

/**
 * A simple text-based list of the locations of the items, with each item on a new line.
 *
 * @author Christophe Delory
 * @version $Revision: 91 $
 */
abstract class AbstractM3UProvider implements SpecificPlaylistProvider {

  private static final String EXTM3U = "#EXTM3U";

  private static final String EXTINF = "#EXTINF";

  /**
   * The longest duration, in seconds, which can be converted to milliseconds.
   */
  private static final BigDecimal MAX_DURATION_SECONDS = BigDecimal.valueOf(Long.MAX_VALUE / 1000L);

  private static final BigDecimal HALF_A_SECOND = new BigDecimal("0.5");

  /**
   * The text encoding of a playlist which has no byte order mark, and is not valid UTF-8.
   */
  private static final Charset NOT_UTF8_ENCODING = PlaylistTextReader.WINDOWS_1252;

  /**
   * Reads a playlist.
   * The text encoding is taken from the byte order mark, if there is one.
   * Otherwise the playlist is read as UTF-8 if it holds non-ASCII characters and is valid UTF-8,
   * and with the default text encoding if not.
   * A playlist which is not valid UTF-8 is not read as UTF-8: if that is the default text encoding, it is read as windows-1252.
   * The playlist is an Extension M3U if it holds the <code>#EXTM3U</code> header, or an <code>#EXTINF</code> directive.
   *
   * @param m3uPlaylist     the playlist to fill.
   * @param inputStream     the stream to read from.
   * @param defaultEncoding the default text encoding of the playlist type.
   * @return the playlist read.
   * @throws IOException if any I/O error occurs.
   */
  protected SpecificPlaylist readPlaylist(final AbstractM3U m3uPlaylist, final InputStream inputStream, final Charset defaultEncoding) throws IOException {

    final BOMInputStream bomInputStream;
    try {
      bomInputStream = wrapInBomStream(inputStream);
    } catch (UncheckedIOException e) {
      // Reading the first bytes of the playlist failed
      throw e.getCause();
    }
    final boolean hasBom = bomInputStream.hasBOM();
    final ByteOrderMark bom = bomInputStream.getBOM();
    final byte[] content = bomInputStream.readAllBytes();

    final Charset encoding = hasBom ? Charset.forName(bom.getCharsetName()) : detectTextEncoding(content, defaultEncoding);

    final BufferedReader reader = new BufferedReader(new StringReader(new String(content, encoding)));

    m3uPlaylist.setProvider(this);
    m3uPlaylist.setTextEncoding(encoding);
    m3uPlaylist.setByteOrderMark(hasBom);

    String line;
    String songName = null;
    long songLength = -1L;
    String attributes = null;
    // The directives and comments since the last entry
    List<String> directives = new ArrayList<>();
    boolean first = true;

    while ((line = reader.readLine()) != null) // May throw IOException.
    {
      line = line.trim();

      if (line.length() > 0) {
        final char firstChar = line.charAt(0); // Shall not throw IndexOutOfBoundsException.

        // Exclude what looks like an XML file, or a Windows .ini file.
        // Files or URLs "usually" don't begin with such characters.
        if ((firstChar == '<') || (firstChar == '[')) {
          throw new IllegalArgumentException("Doesn't seem to be a M3U playlist (and related ones)");
        } else if (firstChar == '#') {
          final String directive = line.toUpperCase(Locale.ROOT);
          if (isDirective(directive, EXTINF)) {
            if (first) {
              // What precedes the first entry belongs to the playlist
              m3uPlaylist.getHeaderDirectives().addAll(directives);
              directives = new ArrayList<>();
              first = false;
            }
            final int titleIndex = indexOfExtInfTitle(line);
            songName = titleIndex < 0 ? null : line.substring(titleIndex);
            songLength = parseExtInfDuration(line);
            attributes = extInfAttributes(line, titleIndex);
            // Some playlists have no header
            m3uPlaylist.setExtensionM3U(true);
          } else if (isDirective(directive, EXTM3U) && first && !m3uPlaylist.isExtensionM3U()) {
            // The header, also behind comments, which are written behind it
            m3uPlaylist.setExtensionM3U(true);
            final String headerAttributes = line.substring(EXTM3U.length()).trim();
            m3uPlaylist.setHeaderAttributes(headerAttributes.isEmpty() ? null : headerAttributes);
          } else if (isDirective(directive, EXTM3U)) {
            // A header which is repeated further on, as in playlists which have been joined
            m3uPlaylist.setExtensionM3U(true);
            directives.add(line);
          } else {
            // Another directive, like #EXTVLCOPT or #EXTGRP, or a comment: kept as it is
            directives.add(line);
          }
        } else {
          final Resource resource = new Resource(); // NOPMD Avoid instantiating new objects inside loops
          resource.setLocation(line);
          resource.setName(songName); // songName may be null.

          resource.setLength(songLength);
          if (first && attributes == null) {
            // An entry without #EXTINF directive: what precedes the first entry belongs to the playlist
            m3uPlaylist.getHeaderDirectives().addAll(directives);
          } else {
            resource.getDirectives().addAll(directives);
          }
          if (attributes != null && !attributes.isEmpty()) {
            try {
              resource.setAttributes(attributes);
            } catch (IllegalArgumentException e) {
              // Attributes with a quote which is not closed cannot be written back: they are left out, as before
              resource.setAttributes(null);
            }
          }

          m3uPlaylist.getResources().add(resource);

          songName = null;
          songLength = -1L;
          attributes = null;
          directives = new ArrayList<>();
          first = false;
        }
      }
    }

    // What follows the last entry, like #EXT-X-ENDLIST
    if (m3uPlaylist.getResources().isEmpty()) {
      m3uPlaylist.getHeaderDirectives().addAll(directives);
    } else {
      m3uPlaylist.getFooterDirectives().addAll(directives);
    }

    return m3uPlaylist;
  }

  /**
   * Gives the attributes of an <code>#EXTINF</code> directive: <code>#EXTINF:&lt;duration&gt; [&lt;attributes&gt;],&lt;title&gt;</code>.
   *
   * @param line       an <code>#EXTINF</code> directive.
   * @param titleIndex the index of the first character of the title, <code>-1</code> if there is no title.
   * @return the attributes, empty if there are none. Not <code>null</code>.
   */
  static String extInfAttributes(final String line, final int titleIndex) {
    if (line.length() <= EXTINF.length() || line.charAt(EXTINF.length()) != ':') {
      return "";
    }
    final int end = titleIndex < 0 ? line.length() : titleIndex - 1;
    int start = EXTINF.length() + 1;
    while (start < end && Character.isWhitespace(line.charAt(start))) {
      start++;
    }
    // Skips the duration
    while (start < end && !Character.isWhitespace(line.charAt(start))) {
      start++;
    }
    return start >= end ? "" : line.substring(start, end).trim();
  }

  /**
   * Tests if a line is the given directive, and not a longer directive or a comment starting with the same text.
   *
   * @param line      a line, in upper case.
   * @param directive the name of the directive, like <code>#EXTINF</code>.
   * @return <code>true</code> if the line is the directive, with or without a value.
   */
  static boolean isDirective(final String line, final String directive) {
    if (!line.startsWith(directive)) {
      return false;
    }
    if (line.length() == directive.length()) {
      return true;
    }
    final char next = line.charAt(directive.length());
    return next == ':' || next == ',' || Character.isWhitespace(next);
  }

  /**
   * Searches for the title in an <code>#EXTINF</code> directive: <code>#EXTINF:&lt;duration&gt; [&lt;attributes&gt;],&lt;title&gt;</code>.
   * The title follows the first comma which is not part of a quoted attribute value, like in <code>group-title="News, sport"</code>.
   *
   * @param line an <code>#EXTINF</code> directive.
   * @return the index of the first character of the title, <code>-1</code> if there is no title.
   */
  static int indexOfExtInfTitle(final String line) {
    boolean quoted = false;

    for (int i = 0; i < line.length(); i++) {
      final char c = line.charAt(i);

      if (c == '"') {
        quoted = !quoted;
      } else if (c == ',' && !quoted) {
        return i + 1;
      }
    }

    if (!quoted) {
      // The only commas are part of quoted attribute values: there is no title.
      return -1;
    }

    // Unbalanced quotes: fall back to the first comma.
    final int firstComma = line.indexOf(',');
    return firstComma < 0 ? -1 : firstComma + 1;
  }

  /**
   * Parses the duration of an <code>#EXTINF</code> directive: <code>#EXTINF:&lt;duration&gt; [&lt;attributes&gt;],&lt;title&gt;</code>.
   * The duration may have decimals, in which case it is rounded to the nearest second.
   *
   * @param line an <code>#EXTINF</code> directive.
   * @return the duration in seconds, <code>-1</code> if the duration is negative, missing, not a number, or too large to be held in milliseconds.
   */
  static long parseExtInfDuration(final String line) {
    // The colon directly follows the directive name: a colon further on is part of the title.
    if (line.length() <= EXTINF.length() || line.charAt(EXTINF.length()) != ':') {
      return -1L;
    }

    int start = EXTINF.length() + 1;
    while (start < line.length() && Character.isWhitespace(line.charAt(start))) {
      start++;
    }

    int end = start;
    while (end < line.length() && line.charAt(end) != ',' && !Character.isWhitespace(line.charAt(end))) {
      end++;
    }

    try {
      final BigDecimal seconds = new BigDecimal(line.substring(start, end));
      // Reject a negative duration, and a duration which cannot be held in milliseconds
      if (seconds.signum() < 0 || seconds.compareTo(MAX_DURATION_SECONDS) > 0) {
        return -1L;
      }
      // Less than half a second rounds to zero.
      // Answer it here: rounding a duration like 1e-2147483647 takes a huge amount of memory, or fails.
      if (seconds.compareTo(HALF_A_SECOND) < 0) {
        return 0L;
      }
      return seconds.setScale(0, RoundingMode.HALF_UP).longValue();
    } catch (NumberFormatException | ArithmeticException e) {
      return -1L;
    }
  }

  /**
   * Searches for a byte order mark at the start of a playlist, as reading does.
   *
   * @param content the bytes of the playlist.
   * @return the text encoding of the byte order mark, <code>null</code> if the playlist does not start with one.
   */
  static Charset findByteOrderMark(final byte[] content) {
    try (BOMInputStream bomInputStream = wrapInBomStream(new ByteArrayInputStream(content))) {
      return bomInputStream.hasBOM() ? Charset.forName(bomInputStream.getBOM().getCharsetName()) : null;
    } catch (IOException | UncheckedIOException e) {
      // Reading from memory does not fail
      throw new IllegalStateException(e);
    }
  }

  /**
   * Gives the text encoding a playlist without byte order mark is read in.
   *
   * @param content         the bytes of the playlist.
   * @param defaultEncoding the default text encoding of the playlist type.
   * @return the text encoding the playlist is read in.
   */
  static Charset detectTextEncoding(final byte[] content, final Charset defaultEncoding) {
    if (isAscii(content)) {
      return defaultEncoding;
    }
    if (isUtf8(content)) {
      return StandardCharsets.UTF_8;
    }
    // Reading it as UTF-8 would replace every non-ASCII character
    return StandardCharsets.UTF_8.equals(defaultEncoding) ? NOT_UTF8_ENCODING : defaultEncoding;
  }

  private static boolean isAscii(final byte[] content) {
    for (byte b : content) {
      if (b < 0) {
        return false;
      }
    }
    return true;
  }

  /**
   * Tests if the given content is valid UTF-8.
   * Text in a single byte encoding, like windows-1252, with non-ASCII characters is almost never valid UTF-8.
   *
   * @param content the content to test.
   * @return <code>true</code> if the content can be read as UTF-8.
   */
  private static boolean isUtf8(final byte[] content) {
    try {
      StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(content));
      return true;
    } catch (CharacterCodingException e) {
      return false;
    }
  }

  /**
   * Adds the resources referenced in the specified generic playlist component to the input list.
   *
   * @param resources the resulting list of resources. Shall not be <code>null</code>.
   * @param component the generic playlist component to handle. Shall not be <code>null</code>.
   * @deprecated no longer used by this provider, kept for subclasses which call it.
   */
  @Deprecated
  protected void addToPlaylist(final List<Resource> resources, final AbstractPlaylistComponent component) {
    PlaylistFlattener.forEachContent(component, "M3U", content -> addResource(resources, content));
  }

  /**
   * Adds one resource for the specified content to the input list.
   *
   * @param resources the resulting list of resources. Shall not be <code>null</code>.
   * @param content   the content of the entry to add. Shall not be <code>null</code>.
   */
  static void addResource(final List<Resource> resources, final Content content) {
    final Resource resource = new Resource();
    resource.setLocation(content.toString());

    if (content.getDuration() >= 0L) {
      resource.setLength((content.getDuration() + 999L) / 1000L);
    }

    resources.add(resource); // Shall not throw UnsupportedOperationException, ClassCastException, NullPointerException, IllegalArgumentException.
  }
}
