package com.alananasss.kittytune.ui.recognition

object AnimationCache {
    val backgroundJson: String by lazy {
        com.alananasss.kittytune.core.BundledResources.readText("raw/background_animation.json") ?: ""
    }
}
