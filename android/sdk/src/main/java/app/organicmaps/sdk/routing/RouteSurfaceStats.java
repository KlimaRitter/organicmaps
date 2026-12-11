package app.organicmaps.sdk.routing;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;

/** Length of the built route per surface and per way type, in meters. */
public final class RouteSurfaceStats
{
  // Indexes into surfaceMeters, matching route_surface::Surface in the core.
  public static final int SURFACE_PAVED_GOOD = 0;
  public static final int SURFACE_PAVED_BAD = 1;
  public static final int SURFACE_UNPAVED_GOOD = 2;
  public static final int SURFACE_UNPAVED_BAD = 3;
  public static final int SURFACE_UNKNOWN = 4;

  // Indexes into wayMeters, matching route_surface::Way in the core.
  public static final int WAY_PATH = 0;
  public static final int WAY_FOOTWAY = 1;
  public static final int WAY_CYCLEWAY = 2;
  public static final int WAY_TRACK = 3;
  public static final int WAY_MINOR_ROAD = 4;
  public static final int WAY_MAJOR_ROAD = 5;
  public static final int WAY_STEPS = 6;
  public static final int WAY_FERRY = 7;
  public static final int WAY_OTHER = 8;

  @NonNull
  public final double[] surfaceMeters;
  @NonNull
  public final double[] wayMeters;

  // The route split into runs of equal classes, in route order: where each run ends, in meters from the start,
  // and its surface and way type indexes.
  @NonNull
  public final double[] runEndMeters;
  @NonNull
  public final int[] runSurfaces;
  @NonNull
  public final int[] runWays;

  // Called from JNI.
  @Keep
  public RouteSurfaceStats(@NonNull double[] surfaceMeters, @NonNull double[] wayMeters, @NonNull double[] runEndMeters,
                           @NonNull int[] runSurfaces, @NonNull int[] runWays)
  {
    this.surfaceMeters = surfaceMeters;
    this.wayMeters = wayMeters;
    this.runEndMeters = runEndMeters;
    this.runSurfaces = runSurfaces;
    this.runWays = runWays;
  }
}
