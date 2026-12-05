package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
  @Serializable data object Splash : AppRoute

  @Serializable data object Dashboard : AppRoute

  @Serializable data object NumberManager : AppRoute

  @Serializable data object ImportNumbers : AppRoute

  @Serializable data object TargetGroup : AppRoute

  @Serializable data object Permissions : AppRoute

  @Serializable data object OperationProgress : AppRoute

  @Serializable data object OperationHistory : AppRoute

  @Serializable data object Settings : AppRoute
}
