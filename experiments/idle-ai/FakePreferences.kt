package com.alananasss.kittytune.data.local
data class Window(val seconds: Int)
class PlayerPreferences {
    var aiShowBadge = false
    var aiAutoSkip = false
    var aiDetectionWindow = Window(4)
}
