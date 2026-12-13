package io.github.borewit.lizzy.playlist.asx;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * The time value of an ASX <code>DURATION</code> element, in the form <code>hh:mm:ss.fract</code>.
 */
final class AsxDuration {

  private static final BigDecimal SIXTY = BigDecimal.valueOf(60);
  private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
  private static final BigDecimal MAX_MILLIS = BigDecimal.valueOf(Long.MAX_VALUE);

  private AsxDuration() {
  }

  /**
   * Reads a time value.
   * The hours, or the hours and the minutes, may be left out, and so may the fraction of the seconds.
   *
   * @param value a time value, like <code>00:03:25.5</code>. May be <code>null</code>.
   * @return the duration in milliseconds, <code>null</code> if the value is not a time value.
   */
  static Long parse(final String value) {
    if (value == null) {
      return null;
    }
    final String[] parts = value.trim().split(":", -1);
    if (parts.length > 3) {
      return null;
    }
    BigDecimal seconds = BigDecimal.ZERO;
    for (int i = 0; i < parts.length; i++) {
      final boolean last = i == parts.length - 1;
      if (!parts[i].matches(last ? "\\d{1,18}(\\.\\d{0,9})?|\\.\\d{1,9}" : "\\d{1,18}")) {
        return null;
      }
      seconds = seconds.multiply(SIXTY).add(new BigDecimal(parts[i].endsWith(".") ? parts[i] + "0" : parts[i]));
    }
    final BigDecimal millis = seconds.multiply(THOUSAND).setScale(0, RoundingMode.HALF_UP);
    return millis.compareTo(MAX_MILLIS) > 0 ? null : millis.longValueExact();
  }

  /**
   * Writes a time value.
   *
   * @param millis a duration in milliseconds, which is not negative.
   * @return the time value, like <code>00:03:25.500</code>, without fraction for whole seconds.
   */
  static String format(final long millis) {
    final long seconds = millis / 1000L;
    final String whole = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L);
    final long fraction = millis % 1000L;
    return fraction == 0L ? whole : whole + String.format(Locale.ROOT, ".%03d", fraction);
  }
}
