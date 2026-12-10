package app.organicmaps.util;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.interpolator.view.animation.FastOutLinearInInterpolator;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;
import androidx.interpolator.view.animation.LinearOutSlowInInterpolator;
import app.organicmaps.R;

/// Small, consistent motion vocabulary for the redesigned UI: press feedback and animated visibility.
public final class Motion
{
  public static final long DURATION_SHORT = 150;
  public static final long DURATION_MEDIUM = 250;

  private static final long STAGGER_DELAY = 30;
  private static final float PRESSED_SCALE = 0.92f;
  private static final float HIDDEN_SCALE = 0.85f;

  public static final Interpolator EMPHASIZED = new FastOutSlowInInterpolator();
  public static final Interpolator ENTER = new LinearOutSlowInInterpolator();
  public static final Interpolator EXIT = new FastOutLinearInInterpolator();
  private static final Interpolator RELEASE = new OvershootInterpolator(2.5f);

  private Motion() {}

  /// Shrinks views slightly while they are pressed and lets them spring back on release.
  @SuppressLint("ClickableViewAccessibility")
  public static void pressFeedback(@Nullable View... views)
  {
    if (views == null)
      return;
    for (View view : views)
    {
      if (view == null)
        continue;
      view.setOnTouchListener((v, event) -> {
        switch (event.getActionMasked())
        {
        case MotionEvent.ACTION_DOWN ->
          v.animate()
              .setStartDelay(0)
              .scaleX(PRESSED_SCALE)
              .scaleY(PRESSED_SCALE)
              .setDuration(DURATION_SHORT)
              .setInterpolator(EMPHASIZED);
        case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
          v.animate().setStartDelay(0).scaleX(1f).scaleY(1f).setDuration(DURATION_MEDIUM).setInterpolator(RELEASE);
        default ->
        {
        }
        }
        return false;
      });
    }
  }

  /// Fades and scales a floating control in or out. Repeated calls with the same state are no-ops.
  public static void popIf(boolean show, @NonNull View view)
  {
    if (!setTarget(view, show))
      return;
    // Replacing the listener drops a pending hide, so its end callback won't run.
    final ViewPropertyAnimator animator = view.animate().setStartDelay(0).setListener(null);
    view.setTag(R.id.motion_hiding, null);
    if (show)
    {
      if (view.getVisibility() != View.VISIBLE)
      {
        view.setAlpha(0f);
        view.setScaleX(HIDDEN_SCALE);
        view.setScaleY(HIDDEN_SCALE);
        view.setVisibility(View.VISIBLE);
      }
      animator.alpha(1f).scaleX(1f).scaleY(1f).setDuration(DURATION_MEDIUM).setInterpolator(ENTER);
    }
    else
    {
      if (view.getVisibility() != View.VISIBLE)
        return;
      animator.alpha(0f)
          .scaleX(HIDDEN_SCALE)
          .scaleY(HIDDEN_SCALE)
          .setDuration(DURATION_SHORT)
          .setInterpolator(EXIT)
          .setListener(hideAtEnd(view, View.GONE));
    }
  }

  /// Slides a bar in from or out to the given edge offset (negative = up). Hidden bars become `hiddenVisibility`.
  public static void slideIf(boolean show, @NonNull View view, float offsetPx, int hiddenVisibility)
  {
    if (!setTarget(view, show))
      return;
    // Replacing the listener drops a pending hide, so its end callback won't run.
    final ViewPropertyAnimator animator = view.animate().setStartDelay(0).setListener(null);
    view.setTag(R.id.motion_hiding, null);
    if (show)
    {
      if (view.getVisibility() != View.VISIBLE)
      {
        view.setAlpha(0f);
        view.setTranslationY(offsetPx);
        view.setVisibility(View.VISIBLE);
      }
      animator.alpha(1f).translationY(0f).setDuration(DURATION_MEDIUM).setInterpolator(EMPHASIZED);
    }
    else
    {
      if (view.getVisibility() != View.VISIBLE)
      {
        view.setVisibility(hiddenVisibility);
        return;
      }
      animator.alpha(0f)
          .translationY(offsetPx)
          .setDuration(DURATION_SHORT)
          .setInterpolator(EXIT)
          .setListener(hideAtEnd(view, hiddenVisibility));
    }
  }

  /// Lets the children of a freshly filled container rise into place one after another.
  public static void staggerIn(@NonNull ViewGroup container)
  {
    final float rise = container.getResources().getDimension(R.dimen.motion_rise_distance);
    for (int i = 0; i < container.getChildCount(); ++i)
    {
      final View child = container.getChildAt(i);
      child.setAlpha(0f);
      child.setTranslationY(rise);
      child.animate()
          .alpha(1f)
          .translationY(0f)
          .setStartDelay(i * STAGGER_DELAY)
          .setDuration(DURATION_MEDIUM)
          .setInterpolator(ENTER);
    }
  }

  /// Fades new content in with a short rise, e.g. when a sheet switches to another object.
  public static void contentChange(@NonNull View view)
  {
    view.setAlpha(0f);
    view.setTranslationY(view.getResources().getDimension(R.dimen.motion_rise_distance));
    view.animate().setStartDelay(0).alpha(1f).translationY(0f).setDuration(DURATION_MEDIUM).setInterpolator(ENTER);
  }

  /// Returns true when the view should start animating towards the requested state.
  private static boolean setTarget(@NonNull View view, boolean show)
  {
    final Object previous = view.getTag(R.id.motion_target_visible);
    view.setTag(R.id.motion_target_visible, show);
    if (previous == null || (Boolean) previous != show)
      return true;
    // Same target: catch up only if someone else changed the visibility and no exit animation is running.
    final boolean visible = view.getVisibility() == View.VISIBLE;
    return visible != show && view.getTag(R.id.motion_hiding) == null;
  }

  @NonNull
  private static Animator.AnimatorListener hideAtEnd(@NonNull View view, int visibility)
  {
    view.setTag(R.id.motion_hiding, Boolean.TRUE);
    return new AnimatorListenerAdapter() {
      private boolean mCanceled;

      @Override
      public void onAnimationCancel(Animator animation)
      {
        mCanceled = true;
      }

      @Override
      public void onAnimationEnd(Animator animation)
      {
        view.setTag(R.id.motion_hiding, null);
        if (!mCanceled)
          view.setVisibility(visibility);
      }
    };
  }
}
