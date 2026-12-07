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
package io.github.borewit.lizzy.playlist;

import io.github.borewit.lizzy.content.type.ContentType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.*;

/**
 * The {@link SpecificPlaylist playlist} factory.
 *
 * @author Christophe Delory
 * @version $Revision: 92 $
 */
public final class SpecificPlaylistFactory {
  /**
   * The singleton instance.
   */
  private static volatile SpecificPlaylistFactory _instance = null;

  /**
   * Returns the unique class instance.
   *
   * @return an instance of this class. Shall not be <code>null</code>.
   */
  public static SpecificPlaylistFactory getInstance() {
    synchronized (SpecificPlaylistFactory.class) {
      if (_instance == null) {
        _instance = new SpecificPlaylistFactory();
      }
    }

    return _instance;
  }

  /**
   * The associated service providers loader.
   */
  private final ServiceLoader<SpecificPlaylistProvider> _serviceLoader;

  /**
   * The playlist providers, in the order in which they are tried.
   * A service loader is not safe for use by multiple threads: the providers are loaded once, into a list which is not changed.
   */
  private volatile List<SpecificPlaylistProvider> _providers;

  /**
   * The number of playlist providers which cannot be loaded, after which loading is given up.
   */
  private static final int MAX_PROVIDER_FAILURES = 100;

  /**
   * The logger attached to this provider factory.
   */
  private final Logger logger = LogManager.getLogger(SpecificPlaylistFactory.class);

  /**
   * Builds a new specific playlist factory.
   */
  private SpecificPlaylistFactory() {
    _serviceLoader = ServiceLoader.load(SpecificPlaylistProvider.class);
    _providers = loadProviders();
  }

  /**
   * Refreshes the list of playlist providers managed by this factory.
   * If new providers are added after the instantiation of this factory, you will need to call this method manually.
   */
  public void reloadProviders() {
    synchronized (_serviceLoader) {
      _serviceLoader.reload();
      _providers = loadProviders();
    }
  }

  private List<SpecificPlaylistProvider> loadProviders() {
    synchronized (_serviceLoader) {
      final List<SpecificPlaylistProvider> providers = new ArrayList<>();
      final Iterator<SpecificPlaylistProvider> services = _serviceLoader.iterator();
      // A provider which cannot be loaded is left out, the others are still used
      for (int failures = 0; failures < MAX_PROVIDER_FAILURES; ) {
        try {
          if (!services.hasNext()) {
            break;
          }
          providers.add(services.next());
        } catch (ServiceConfigurationError e) {
          failures++;
          logger.warn("A playlist provider cannot be loaded: " + e);
        }
      }
      return Collections.unmodifiableList(providers);
    }
  }

  /**
   * Reads a playlist from the specified playlistPath.
   *
   * @param playlistPath Path to playlist contents. Shall not be <code>null</code>.
   * @param options      Options passed to java.nio.file.Files.newInputStream()
   * @return A new playlist instance, or <code>null</code> if no provider handles the file extension.
   * @throws NullPointerException if <code>playlistPath</code> is <code>null</code>.
   * @throws IOException          if an I/O exception occurs, or if no provider of the file extension reads the playlist.
   * @see SpecificPlaylistProvider#readFrom
   * @see #readFrom(File)
   * @see java.nio.file.Files#newInputStream(Path, OpenOption...)
   */
  public SpecificPlaylist readFrom(Path playlistPath, OpenOption... options) throws IOException {
    List<SpecificPlaylistProvider> playlistProviders = this.findProvidersByExtension(playlistPath);
    IOException failure = null;
    for (SpecificPlaylistProvider playlistProvider : playlistProviders) {
      try (InputStream is = Files.newInputStream(playlistPath, options)) {
        try {
          SpecificPlaylist specificPlaylist = playlistProvider.readFrom(is);
          if (specificPlaylist != null)
            return specificPlaylist;
        } catch (IOException | RuntimeException e) {
          // A provider rejects a playlist which is not in its format with an unchecked exception: the next provider is tried
          final IOException providerFailure = new IOException(String.format("Failed to read playlist using provider-id=%s: \"%s\"", playlistProvider.getId(), playlistPath), e);
          if (failure == null) {
            failure = providerFailure;
          } else {
            failure.addSuppressed(providerFailure);
          }
        }
      }
    }
    if (failure != null) {
      throw failure;
    }
    if (!playlistProviders.isEmpty()) {
      // A provider gives no playlist, without failing, for a document which is not in its format
      throw new IOException(String.format("Not a playlist in the format of its file extension: \"%s\"", playlistPath));
    }
    return null;
  }

  /**
   * Reads a playlist from the specified URL.
   *
   * @param url An URL to playlist contents. Shall not be <code>null</code>.
   * @return A new playlist instance, or <code>null</code> if the format has been recognized, but the playlist is malformed.
   * @throws NullPointerException if <code>url</code> is <code>null</code>.
   * @throws IOException          if an I/O exception occurs.
   * @see SpecificPlaylistProvider#readFrom
   * @see #readFrom(File)
   */
  public SpecificPlaylist readFrom(final URL url) throws IOException {
    SpecificPlaylist ret = null;

    for (SpecificPlaylistProvider service : _providers) {
      final URLConnection urlConnection = url.openConnection(); //  Throws NullPointerException if url is null. May throw IOException.
      urlConnection.setAllowUserInteraction(false); // Shall not throw IllegalStateException.
      urlConnection.setConnectTimeout(10000); // Shall not throw IllegalArgumentException.
      urlConnection.setDoInput(true); // Shall not throw IllegalStateException.
      urlConnection.setDoOutput(false); // Shall not throw IllegalStateException.
      urlConnection.setReadTimeout(60000); // Shall not throw IllegalArgumentException.
      urlConnection.setUseCaches(true); // Shall not throw IllegalStateException.

      urlConnection.connect(); // May throw SocketTimeoutException, IOException.

      final String contentEncoding = urlConnection.getContentEncoding(); // May be null.
      //final int contentLength = urlConnection.getContentLength(); // May be negative.
      //final String contentType = urlConnection.getContentType(); // May be null.

      final InputStream in = urlConnection.getInputStream(); // May throw IOException, UnknownServiceException.
      try {
        ret = service.readFrom(in); // May throw Exception. Shall not throw NullPointerException because of in.
        if (ret == null) continue;
        break;
      } catch (Exception e) {
        // Ignore it.
        if (logger.isTraceEnabled()) {
          logger.trace("Playlist provider " + service.getId() + " cannot unmarshal <" + url + ">", e);
        } else if (logger.isDebugEnabled()) {
          logger.debug("Playlist provider " + service.getId() + " cannot unmarshal <" + url + ">: " + e);
        }
      } finally {
        in.close(); // May throw IOException.
      }
    }

    return ret;
  }

  /**
   * Reads a playlist from the specified file instance.
   *
   * @param file an file representing playlist contents. Shall not be <code>null</code>.
   * @return a new playlist instance, or <code>null</code> if the format has been recognized, but the playlist is malformed.
   * @throws NullPointerException if <code>file</code> is <code>null</code>.
   * @throws SecurityException    if a required system property value cannot be accessed.
   * @throws IOException          if an I/O exception occurs.
   * @see #readFrom(URL)
   */
  public SpecificPlaylist readFrom(final File file) throws IOException {
    return readFrom(file.toURI().toURL()); // Throws NullPointerException if file is null. May throw SecurityException, IOException. Shall not throw IllegalArgumentException.
  }

  /**
   * Get provider got given playlist-format
   *
   * @param playlistFormat the unique string identifying a type of specific playlists.
   * @return a provider, or <code>null</code> if provided playlistFormat was null.
   * @throws NullPointerException if <code>id</code> is <code>null</code>.
   * @see #findProvidersByExtension(String)
   */
  public SpecificPlaylistProvider getProvider(final PlaylistFormat playlistFormat) {
    return playlistFormat == null ? null : findProviderById(playlistFormat.name());
  }

  /**
   * Searches for a provider handling the type of specific playlists identified by the given string.
   *
   * @param id the unique string identifying a type of specific playlists. Not case-sensitive. Shall not be <code>null</code>.
   * @return a provider, or <code>null</code> if none was found.
   * @throws NullPointerException if <code>id</code> is <code>null</code>.
   * @see #findProvidersByExtension(String)
   */
  public SpecificPlaylistProvider findProviderById(final String id) {
    SpecificPlaylistProvider ret = null;

    for (SpecificPlaylistProvider service : _providers) {
      if (id.equalsIgnoreCase(service.getId())) // Throws NullPointerException if id is null.
      {
        ret = service;
        break;
      }
    }

    return ret;
  }

  /**
   * Searches for providers handling the specific playlist files with the given extension string.
   *
   * @param playlistPath a playlist path, or a simple extension string (with the leading '.' character, if appropriate). Not case sensitive. Shall not be <code>null</code>.
   * @return a provider, or <code>null</code> if none was found.
   * @throws NullPointerException if <code>filename</code> is <code>null</code>.
   * @see #findProviderById
   */
  public List<SpecificPlaylistProvider> findProvidersByExtension(final Path playlistPath) {
    return findProvidersByExtension(playlistPath.getFileName().toString());
  }

  /**
   * Searches for providers handling the specific playlist files with the given extension string.
   *
   * @param filename a playlist file-name, or a simple extension string (with the leading '.' character, if appropriate). Not case sensitive. Shall not be <code>null</code>.
   * @return a provider, or <code>null</code> if none was found.
   * @throws NullPointerException if <code>filename</code> is <code>null</code>.
   * @see #findProviderById
   */
  public List<SpecificPlaylistProvider> findProvidersByExtension(final String filename) {
    List<SpecificPlaylistProvider> specificPlaylistProviders = new LinkedList<>();
    final String name = filename.toLowerCase(Locale.ENGLISH); // Throws NullPointerException if filename is null.


    for (SpecificPlaylistProvider service : _providers) {
      final ContentType[] types = service.getContentTypes();

      for (ContentType type : types) {
        if (type.matchExtension(name)) {
          specificPlaylistProviders.add(service);
        }
      }
    }

    return specificPlaylistProviders;
  }

  /**
   * Lists all currently installed playlist providers.
   *
   * @return a list of specific playlist providers. May be empty but not <code>null</code>.
   * @see #findProvidersByExtension
   * @see #findProviderById
   * @since 0.2.0
   */
  public List<SpecificPlaylistProvider> getProviders() {
    return new ArrayList<>(_providers);
  }
}
