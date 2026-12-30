package com.lopa.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Record : NavKey

@Serializable data object Recordings : NavKey

@Serializable data object Preferences : NavKey
