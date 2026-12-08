package io.github.borewit.lizzy.playlist.internal;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The windows-1252 text encoding, as Windows and the WHATWG Encoding Standard define it.
 * The bytes 0x81, 0x8D, 0x8F, 0x90 and 0x9D, which have no character in windows-1252, are the C1 control characters of the same value.
 * The windows-1252 encoding of the JDK reads these bytes as U+FFFD, which would change a location on a round trip.
 * With this encoding every byte is read as a character, and written back as the same byte.
 */
final class Windows1252 extends Charset {

  /**
   * The character of every byte.
   */
  private static final char[] CHARACTERS = new char[256];

  /**
   * The byte of every character from U+0080, the characters below are the bytes of the same value.
   */
  private static final Map<Character, Byte> BYTES = new HashMap<>();

  static {
    final Charset jdkWindows1252 = Charset.forName("windows-1252");
    for (int b = 0; b < 256; b++) {
      final char c = new String(new byte[]{(byte) b}, jdkWindows1252).charAt(0);
      CHARACTERS[b] = c == '\uFFFD' ? (char) b : c;
      if (CHARACTERS[b] >= 0x80) {
        BYTES.put(CHARACTERS[b], (byte) b);
      }
    }
  }

  Windows1252() {
    super("windows-1252", new String[]{"cp1252"});
  }

  @Override
  public boolean contains(final Charset charset) {
    return charset instanceof Windows1252 || StandardCharsets.US_ASCII.equals(charset);
  }

  @Override
  public CharsetDecoder newDecoder() {
    return new CharsetDecoder(this, 1f, 1f) {
      @Override
      protected CoderResult decodeLoop(final ByteBuffer in, final CharBuffer out) {
        while (in.hasRemaining()) {
          if (!out.hasRemaining()) {
            return CoderResult.OVERFLOW;
          }
          out.put(CHARACTERS[in.get() & 0xFF]);
        }
        return CoderResult.UNDERFLOW;
      }
    };
  }

  @Override
  public CharsetEncoder newEncoder() {
    return new CharsetEncoder(this, 1f, 1f, new byte[]{'?'}) {
      @Override
      protected CoderResult encodeLoop(final CharBuffer in, final ByteBuffer out) {
        while (in.hasRemaining()) {
          final char c = in.get(in.position());
          final Byte b = c < 0x80 ? Byte.valueOf((byte) c) : BYTES.get(c);
          if (b != null) {
            if (!out.hasRemaining()) {
              return CoderResult.OVERFLOW;
            }
            out.put(b);
            in.position(in.position() + 1);
          } else if (Character.isHighSurrogate(c)) {
            if (in.remaining() < 2) {
              return CoderResult.UNDERFLOW;
            }
            // A character outside the basic multilingual plane, or an unpaired surrogate
            return Character.isLowSurrogate(in.get(in.position() + 1)) ? CoderResult.unmappableForLength(2) : CoderResult.malformedForLength(1);
          } else if (Character.isLowSurrogate(c)) {
            return CoderResult.malformedForLength(1);
          } else {
            return CoderResult.unmappableForLength(1);
          }
        }
        return CoderResult.UNDERFLOW;
      }
    };
  }
}
