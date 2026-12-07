package io.github.borewit.lizzy.playlist.smil20.xml;

import jakarta.xml.bind.annotation.adapters.XmlAdapter;

/**
 * XML adapter for SMIL Repeat Value
 * see <a href=https://www.w3.org/TR/SMIL20/smil-timing.html#Timing-RepeatValueSyntax>SMIL Timing-Repeat Value Syntax</a>
 */
public class RepeatValueXmlAdapter extends XmlAdapter<String, Float> {
  public static final String indefinite = "indefinite";

  /**
   * The repeat count of a playlist component which is repeated indefinitely.
   */
  private static final Float INDEFINITE_REPEAT_COUNT = -1.0f;

  /**
   * Encodes a repeat count.
   *
   * @param repeatCount the repeat count, negative or infinite if indefinite. Can be null.
   * @return the SMIL repeat value, null if undefined.
   * @throws IllegalArgumentException if the repeat count is zero or not a number, which SMIL cannot hold.
   */
  @Override
  public String marshal(Float repeatCount) {
    if (repeatCount == null) {
      return null;
    }
    if (repeatCount == 0.0f || repeatCount.isNaN()) {
      throw new IllegalArgumentException("Expected a repeat count greater than 0, or negative if indefinite: " + repeatCount);
    }
    return repeatCount < 0.0f || repeatCount.isInfinite() ? indefinite : repeatCount.toString();
  }

  /**
   * Decodes a SMIL repeat value.
   *
   * @param xmlValue the value to be converted. Can be null.
   * @return the repeat count, null if undefined, negative if indefinite, otherwise a value greater than 0.
   */
  @Override
  public Float unmarshal(String xmlValue) {
    if (xmlValue == null) {
      return null;
    }
    final String value = xmlValue.trim();
    if (indefinite.equalsIgnoreCase(value)) {
      return INDEFINITE_REPEAT_COUNT;
    }
    final float repeatCount = Float.parseFloat(value);
    if (!(repeatCount > 0) || Float.isInfinite(repeatCount)) {
      throw new IllegalArgumentException("Expected a SMIL repeat value greater than 0: " + xmlValue);
    }
    return repeatCount;
  }
}
