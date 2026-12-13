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

import java.util.ArrayList;
import java.util.List;
import io.github.borewit.lizzy.lang.StringUtils;

/**
 * A M3U or PLS playlist resource definition.
 *
 * @author Christophe Delory
 * @version $Revision: 92 $
 */
public class Resource {
  /**
   * The title or name of the resource.
   */
  private String _name = null;

  /**
   * The resource location.
   */
  private String _location = null;

  /**
   * The playtime in seconds.
   */
  private long _seconds = -1L;

  /**
   * The attributes of the #EXTINF directive, as they are in the playlist.
   */
  private String _attributes = null;

  /**
   * The other directives and comments which precede the location.
   */
  private final List<String> _directives = new ArrayList<>();

  /**
   * Returns the name (or title) of this resource.
   * It is likely to be displayed by the player.
   *
   * @return the resource name. May be <code>null</code>.
   * @see #setName
   */
  public String getName() {
    return _name;
  }

  /**
   * Initializes the name (or title) of this resource.
   *
   * @param name a resource name. May be <code>null</code>.
   * @see #getName
   */
  public void setName(final String name) {
    _name = StringUtils.normalize(name);
  }

  /**
   * Returns the location of this resource, as a string.
   *
   * @return the resource location. May be <code>null</code> if not yet initialized.
   * @see #setLocation
   */
  public String getLocation() {
    return _location;
  }

  /**
   * Initializes the location of this resource from the specified string.
   * The string may represent a file or an URL.
   *
   * @param location a resource location. Shall not be <code>null</code>.
   * @throws NullPointerException if <code>location</code> is <code>null</code>.
   * @see #getLocation
   */
  public void setLocation(final String location) {
    _location = location.trim(); // Throws NullPointerException if location is null.
  }

  /**
   * Returns the resource playtime in seconds.
   * Defaults to -1 (unknown).
   *
   * @return a time length in seconds.
   * @see #setLength
   */
  public long getLength() {
    return _seconds;
  }

  /**
   * Initializes the resource playtime in seconds.
   *
   * @param seconds a time length in seconds.
   * @see #getLength
   */
  public void setLength(final long seconds) {
    // Enforce the value of -1.
    if (seconds < 0L) {
      _seconds = -1L;
    } else {
      _seconds = seconds;
    }
  }

  /**
   * Returns the attributes of the <code>#EXTINF</code> directive of this resource,
   * like <code>tvg-id="news" group-title="News, sport"</code> in an IPTV playlist.
   * They are written back as they have been read, between the length and the name.
   *
   * @return the attributes, as they are in the playlist. May be <code>null</code>.
   * @see #setAttributes
   */
  public String getAttributes() {
    return _attributes;
  }

  /**
   * Initializes the attributes of the <code>#EXTINF</code> directive of this resource.
   *
   * @param attributes the attributes, as they are written in the playlist. May be <code>null</code>.
   * @throws IllegalArgumentException if the attributes hold a line break, or a comma which is not in a quoted value:
   *                                  the name of the resource follows the first such comma.
   * @see #getAttributes
   */
  public void setAttributes(final String attributes) {
    final String trimmed = attributes == null ? "" : attributes.trim();
    if (trimmed.indexOf('\n') >= 0 || trimmed.indexOf('\r') >= 0) {
      throw new IllegalArgumentException("Attributes with a line break");
    }
    // The first character of the name would be the one behind that comma
    if (AbstractM3UProvider.indexOfExtInfTitle(trimmed) >= 0 || trimmed.chars().filter(c -> c == '"').count() % 2 != 0) {
      throw new IllegalArgumentException("Attributes with a comma which is not in a quoted value, or with a quote which is not closed");
    }
    _attributes = trimmed.isEmpty() ? null : trimmed;
  }

  /**
   * Returns the directives and comments of this resource: the lines starting with <code>#</code> which precede its location,
   * other than its <code>#EXTINF</code> directive. For example <code>#EXTVLCOPT:network-caching=1000</code> or <code>#EXTGRP:News</code>.
   * They are written back as they are, between the <code>#EXTINF</code> directive and the location.
   *
   * @return a list of lines. May be empty but not <code>null</code>.
   */
  public List<String> getDirectives() {
    return _directives;
  }
}
