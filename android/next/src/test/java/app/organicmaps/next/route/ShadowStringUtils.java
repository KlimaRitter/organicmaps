package app.organicmaps.next.route;

import app.organicmaps.sdk.util.Distance;
import app.organicmaps.sdk.util.StringUtils;
import java.util.Locale;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** Metric distances the way the core formats them. */
@Implements(StringUtils.class)
public class ShadowStringUtils
{
  @Implementation
  protected static Distance nativeFormatDistance(double meters)
  {
    if (meters < 1000)
      return new Distance(meters, String.valueOf(Math.round(meters)), (byte) Distance.Units.Meters.ordinal());
    String km = meters < 10000 ? String.format(Locale.GERMANY, "%.1f", meters / 1000)
                               : String.valueOf(Math.round(meters / 1000));
    return new Distance(meters / 1000, km, (byte) Distance.Units.Kilometers.ordinal());
  }
}
