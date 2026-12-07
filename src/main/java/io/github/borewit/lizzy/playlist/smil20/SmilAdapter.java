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
package io.github.borewit.lizzy.playlist.smil20;

import io.github.borewit.lizzy.content.Content;
import io.github.borewit.lizzy.playlist.*;
import io.github.borewit.lizzy.playlist.xml.smil20.*;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Acts as the root element for all SMIL Host Language conformant language profiles.
 *
 * @author Borewit
 * @author Christophe Delory
 */
public class SmilAdapter implements SpecificPlaylist {
  /**
   * The provider of this specific playlist.
   */
  private final SmilProvider provider;

  private final Smil smil;

  public SmilAdapter(final SmilProvider provider, Smil smil) {
    this.provider = provider;
    this.smil = smil;
  }

  @Override
  public SmilProvider getProvider() {
    return provider;
  }

  @Override
  public void writeTo(final OutputStream out) throws IOException {
    this.provider.writeTo(this.smil, out);
  }

  @Override
  public Playlist toPlaylist() {
    final Playlist ret = new Playlist();

    SmilContainerBody body = this.smil.getBody();

    if (body != null) {
      body.getSeqOrParOrExl()
        .forEach(timingElement -> {
          addToContainer(timingElement, ret.getRootSequence());
        });

      ret.normalize();
    }

    return ret;
  }

  /**
   * Adds the specified SMIL time container, with its media and nested time containers, to the given time container.
   *
   * @param timeContainer    the SMIL element to handle. Shall not be <code>null</code>.
   * @param currentContainer the parent timing container. Shall not be <code>null</code>.
   */
  private void addToContainer(final SmilTimeContainer timeContainer, final AbstractTimeContainer currentContainer) {
    final AbstractTimeContainer container;
    if (timeContainer instanceof SmilSequence) {
      container = new Sequence();
    } else if (timeContainer instanceof SmilParallel) {
      container = new Parallel();
    } else {
      // TODO What can we do with a SmilMutuallyExclusive? More complicated than at first sight...
      // Its media are added to the parent, its nested time containers are left out.
      addMedia(timeContainer, currentContainer);
      return;
    }

    container.setRepeatCount(timeContainer.getRepeatCount());
    currentContainer.addComponent(container);

    // Media and nested time containers, in the order in which they are played
    for (Object child : timeContainer.getSeqOrParOrExl()) {
      if (child instanceof SmilTimeContainer) {
        // Recursion
        addToContainer((SmilTimeContainer) child, container);
      } else if (child instanceof SmilReference) {
        addMedia((SmilReference) child, container);
      }
    }
  }

  /**
   * Adds the media of a SMIL time container to the given time container.
   * Its nested time containers are left out.
   */
  private static void addMedia(final SmilTimeContainer timeContainer, final AbstractTimeContainer container) {
    for (Object child : timeContainer.getSeqOrParOrExl()) {
      if (child instanceof SmilReference) {
        addMedia((SmilReference) child, container);
      }
    }
  }

  /**
   * Adds a SMIL media element to the given time container.
   * A media element without source is left out.
   */
  private static void addMedia(final SmilReference reference, final AbstractTimeContainer container) {
    if (reference.getSrc() != null) {
      final Media media = new Media(new Content(reference.getSrc()));
      media.setRepeatCount(reference.getRepeatCount());
      container.addComponent(media);
    }
  }
}
