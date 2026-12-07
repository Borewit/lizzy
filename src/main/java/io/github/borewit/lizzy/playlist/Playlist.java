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

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;

/**
 * The definition of the top-level element: the playlist.
 *
 * @author Christophe Delory
 * @version $Revision: 92 $
 */
public class Playlist {
  /**
   * The instance logger.
   */
  private final Logger logger = LogManager.getLogger(Playlist.class);

  /**
   * The normalization process.
   */
  private static final PlaylistVisitor NORMALIZATION = new Normalization();

  /**
   * The root sequence of this playlist.
   */
  private final Sequence _rootSequence;

  /**
   * Builds a new and empty playlist.
   */
  public Playlist() {
    _rootSequence = new Sequence();
  }

  /**
   * Returns the root sequence of this playlist.
   *
   * @return a playlist sequence. Shall not be <code>null</code>.
   */
  public Sequence getRootSequence() {
    return _rootSequence;
  }

  /**
   * Normalizes this playlist.
   * Removes media without a source and empty time containers, and flattens time containers where that does not change what is played.
   * The media played by the playlist, their order and the number of times each one is played, are not changed.
   */
  public void normalize() {
    try {
      // By-pass the playlist itself.
      _rootSequence.acceptDown(NORMALIZATION);

      // Re-process it now, as we may have merged two or more sequences before.
      // So just to detect singleton sequences to be moved one level up...
      _rootSequence.acceptDown(NORMALIZATION);
    } catch (Exception e) {
      // Should not occur.
      logger.error("Unexpected error condition", e);
    }
  }

  /**
   * The normalization process.
   */
  private static final class Normalization extends BasePlaylistVisitor {
    private final Logger logger = LogManager.getLogger(Normalization.class);

    @Override
    public void endVisitMedia(final Media target) {
      // Suppress media components with unspecified URI.
      if (target.getSource() == null) {
        logger.info("Removing media with no source: " + target);
        target.getParent().removeComponent(target);
      }
    }

    @Override
    public void endVisitParallel(final Parallel target) {
      endVisitTimeContainer(target);
    }

    @Override
    public void endVisitSequence(final Sequence target) {
      endVisitTimeContainer(target);

      // Special case of the root sequence (thus with no parent) which owns a single sequence:
      // merge the child sequence into the root sequence.
      // Multiply their repeat count if needed.
      if ((target.getParent() == null) && (target.getComponentsNumber() == 1)) {
        final AbstractPlaylistComponent[] targetComponents = target.getComponentsAsArray();

        if (targetComponents[0] instanceof Sequence) {
          final Sequence sequence = (Sequence) targetComponents[0];

          logger.info("Merging root sequence " + target + " with its single child sequence " + sequence);
          target.setRepeatCount(multiplyRepeatCounts(target.getRepeatCount(), sequence.getRepeatCount()));
          final AbstractPlaylistComponent[] components = sequence.getComponentsAsArray();
          target.removeComponent(sequence);

          for (AbstractPlaylistComponent component : components) {
            target.addComponent(component);
          }
        }
      }

      mergeConsecutiveSequences(target);
    }

    /**
     * Finishes the visit of the specified timing container.
     *
     * @param target the element being visited. Shall not be <code>null</code>.
     * @throws NullPointerException if <code>target</code> is <code>null</code>.
     * @see #endVisitSequence
     * @see #endVisitParallel
     */
    private void endVisitTimeContainer(final AbstractTimeContainer target) {
      final AbstractTimeContainer targetParent = target.getParent(); // May be null.

      // Do not remove or even handle the root sequence.
      if (targetParent != null) {
        final int componentsNumber = target.getComponentsNumber();

        if (componentsNumber == 0) {
          // Suppress empty time containers.
          logger.info("Removing empty time container " + target);
          targetParent.removeComponent(target);
          // Done with this time container, as we just removed it from its parent's list.
        } else if (componentsNumber == 1) {
          // Suppress a time container with a single media in it (in fact put it one level up), and multiply their repeat count if needed.
          final AbstractPlaylistComponent[] targetComponents = target.getComponentsAsArray();
          logger.info("Replacing time container " + target + " with its single child component " + targetComponents[0]);
          targetComponents[0].setRepeatCount(multiplyRepeatCounts(targetComponents[0].getRepeatCount(), target.getRepeatCount()));
          target.removeComponent(targetComponents[0]);
          // The child component takes the position of the time container, to keep the order in which the media are played.
          final int targetIndex = targetParent.getComponents().indexOf(target);
          targetParent.removeComponent(target);
          // CAUTION: we must keep a reference to the target's parent, as the last call has reset it.
          targetParent.addComponent(targetIndex, targetComponents[0]);
          // Done with this time container, as we just removed it from its parent's list.
        }
      }
    }

    /**
     * Gives the repeat count of a component in a time container, when the two are replaced by one.
     * A negative repeat count means repeated indefinitely, which the result then is as well.
     */
    private static float multiplyRepeatCounts(final float first, final float second) {
      if (first == 0 || second == 0 || Float.isNaN(first) || Float.isNaN(second)) {
        // Not played at all: a repeat count which is not a number is taken for zero
        return 0;
      }
      return (first < 0 || second < 0) ? -1.0f : first * second;
    }

    /**
     * Merges two consecutive sequences, if both are played exactly once.
     * Repeated sequences are not merged: playing A twice and then B twice is not the same as playing A and B twice.
     *
     * @param target the target sequence. Shall not be <code>null</code>.
     * @throws NullPointerException if <code>target</code> is <code>null</code>.
     */
    private void mergeConsecutiveSequences(final Sequence target) {
      final AbstractPlaylistComponent[] targetComponents = target.getComponentsAsArray();

      // Iterate from last to second.
      for (int i = (targetComponents.length - 1); i > 0; i--) {
        if ((targetComponents[i - 1] instanceof Sequence) && (targetComponents[i] instanceof Sequence)) {
          final Sequence seq1 = (Sequence) targetComponents[i - 1];
          final Sequence seq2 = (Sequence) targetComponents[i];

          if (seq1.getRepeatCount() == 1.0f && seq2.getRepeatCount() == 1.0f) {
            // Append the components of the last (second) sequence to the first one.
            logger.info("Merging sequence " + seq2 + " in sequence " + seq1);

            seq2.getComponents().forEach(seq1::addComponent);

            // Then finally remove the dead sequence.
            target.removeComponent(seq2);
          }
        }
      }
    }
  }

  /**
   * Accepts the specified playlist visitor.
   *
   * @param visitor a visitor. Shall not be <code>null</code>.
   * @throws NullPointerException if <code>visitor</code> is <code>null</code>.
   * @throws Exception            if any error occurs during the visit.
   */
  public void acceptDown(final PlaylistVisitor visitor) throws IOException {
    visitor.beginVisitPlaylist(this); // Throws NullPointerException if visitor is null. May throw Exception.

    _rootSequence.acceptDown(visitor); // May throw Exception.

    visitor.endVisitPlaylist(this); // May throw Exception.
  }

  /**
   * Accepts the specified playlist visitor.
   *
   * @param visitor a visitor. Shall not be <code>null</code>.
   * @throws NullPointerException if <code>visitor</code> is <code>null</code>.
   * @throws Exception            if any error occurs during the visit.
   */
  public void acceptUp(final PlaylistVisitor visitor) throws IOException {
    visitor.beginVisitPlaylist(this); // Throws NullPointerException if visitor is null. May throw Exception.

    visitor.endVisitPlaylist(this); // May throw Exception.
  }
}
