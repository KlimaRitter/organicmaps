package app.organicmaps.next.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

// One motion vocabulary: 150 ms for presses, 250 ms for state changes, springs for things that follow a finger.
object Motion {
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    fun <T> press() = tween<T>(durationMillis = 150, easing = Emphasized)

    fun <T> standard() = tween<T>(durationMillis = 250, easing = Emphasized)

    fun <T> exit() = tween<T>(durationMillis = 200, easing = EmphasizedAccelerate)

    fun <T> sheet() = spring<T>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
}
