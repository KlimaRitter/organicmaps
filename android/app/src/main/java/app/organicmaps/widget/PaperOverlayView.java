package app.organicmaps.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import app.organicmaps.R;
import app.organicmaps.util.ThemeUtils;

/// Draws a faint paper grain and a soft edge vignette over the map so it reads like an old printed map.
/// It never takes touches and only redraws when its size changes.
public class PaperOverlayView extends View
{
  private static final int GRAIN_ALPHA_LIGHT = 30;
  private static final int GRAIN_ALPHA_NIGHT = 14;
  private static final int VIGNETTE_LIGHT = 0x2E4A3418;
  private static final int VIGNETTE_NIGHT = 0x40000000;

  private final Paint mGrainPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
  private final Paint mVignettePaint = new Paint();
  private final boolean mNight;

  public PaperOverlayView(Context context, @Nullable AttributeSet attrs)
  {
    super(context, attrs);
    setClickable(false);
    setFocusable(false);
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    mNight = ThemeUtils.isDarkTheme(context);

    final Bitmap grain = BitmapFactory.decodeResource(getResources(), R.drawable.paper_grain);
    mGrainPaint.setShader(new BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    mGrainPaint.setAlpha(mNight ? GRAIN_ALPHA_NIGHT : GRAIN_ALPHA_LIGHT);
    if (mNight)
      mGrainPaint.setColorFilter(
          new PorterDuffColorFilter(ContextCompat.getColor(context, R.color.text_light), PorterDuff.Mode.SRC_IN));
  }

  @Override
  protected void onSizeChanged(int w, int h, int oldw, int oldh)
  {
    super.onSizeChanged(w, h, oldw, oldh);
    if (w == 0 || h == 0)
      return;
    final float radius = (float) Math.hypot(w, h) / 2f;
    final int edge = mNight ? VIGNETTE_NIGHT : VIGNETTE_LIGHT;
    mVignettePaint.setShader(new RadialGradient(w / 2f, h / 2f, radius,
                                                new int[] {Color.TRANSPARENT, Color.TRANSPARENT, edge},
                                                new float[] {0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
  }

  @Override
  protected void onDraw(@NonNull Canvas canvas)
  {
    canvas.drawPaint(mGrainPaint);
    canvas.drawPaint(mVignettePaint);
  }
}
