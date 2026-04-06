package com.syncspend.app.ui

import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

val lowLatencySpring = spring<Float>(
    stiffness = 400f,
    dampingRatio = 0.75f
)

val lowBouncyPlacement = spring<IntOffset>(
    dampingRatio = 0.8f,
    stiffness = 380f
)

val premiumFadeIn: FiniteAnimationSpec<Float> = tween(durationMillis = 350)
val premiumFadeOut: FiniteAnimationSpec<Float> = tween(durationMillis = 250)

val spatialSpring = spring<IntOffset>(
    dampingRatio = 0.82f,
    stiffness = 320f
)
