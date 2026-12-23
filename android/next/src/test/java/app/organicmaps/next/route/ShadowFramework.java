package app.organicmaps.next.route;

import app.organicmaps.sdk.Framework;
import app.organicmaps.sdk.routing.JunctionInfo;
import java.lang.reflect.Constructor;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

/** A hilly loop of about 24 km with a lake, a wood, a road and a village around it, instead of the native core. */
@Implements(Framework.class)
public class ShadowFramework
{
  static final double LAT = 47.60;
  static final double LON = 11.00;

  @Implementation
  protected static String nativeFormatAltitude(double alt)
  {
    return Math.round(alt) + " m";
  }

  @Implementation
  protected static JunctionInfo[] nativeGetRouteJunctionPoints(double maxDistM) throws Exception
  {
    Constructor<JunctionInfo> c = JunctionInfo.class.getDeclaredConstructor(double.class, double.class);
    c.setAccessible(true);
    int n = 120;
    JunctionInfo[] points = new JunctionInfo[n];
    for (int i = 0; i < n; ++i)
    {
      double t = 2 * Math.PI * i / (n - 1);
      double r = 1 + 0.25 * Math.sin(3 * t);
      points[i] = c.newInstance(LAT + 0.030 * r * Math.sin(t), LON + 0.045 * r * Math.cos(t) - 0.045);
    }
    return points;
  }

  @Implementation
  protected static Object[] nativeGetMapOutline(double minLat, double minLon, double maxLat, double maxLon)
  {
    // Kinds: water, green, road, built-up; coordinates are lat/lon pairs.
    int[] kinds = {0, 2, 3, 5};
    int[] counts = {5, 5, 2, 5};
    double[] coords = {
        LAT + 0.005, LON - 0.06, LAT + 0.015, LON - 0.05, LAT + 0.010, LON - 0.035, LAT, LON - 0.04, LAT + 0.005,
        LON - 0.06,
        LAT - 0.03, LON - 0.02, LAT - 0.015, LON, LAT - 0.03, LON + 0.02, LAT - 0.045, LON, LAT - 0.03, LON - 0.02,
        LAT + 0.05, LON - 0.12, LAT - 0.05, LON + 0.03,
        LAT + 0.035, LON - 0.01, LAT + 0.042, LON, LAT + 0.035, LON + 0.012, LAT + 0.028, LON, LAT + 0.035,
        LON - 0.01,
    };
    return new Object[] {kinds, counts, coords};
  }
}
