package com.example.ui.easteregg

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.model.AtmosphereMode
import com.example.ui.theme.GalaAtmosphereColors

enum class SecretEggMode {
    NONE,
    SUPERNOVA,
    DJ_BOOTH,
    COSMOS_WARP,
    SCRATCH_DECK,
    PROTOCOL_69
}

/**
 * In-memory, zero-hint, visual-only controller for hidden cosmic & DJ modes.
 * Deliberately triggers NO sound effects and NO vibrations.
 */
@Stable
class SecretEggController {
    var activeMode by mutableStateOf(SecretEggMode.NONE)
        private set

    var triggerCount by mutableIntStateOf(0)
        private set

    var onProtocol69Triggered: (() -> Unit)? = null
    var onProtocol69Disabled: (() -> Unit)? = null

    fun tryLibraryCode(raw: String): Boolean {
        val code = raw.trim().lowercase()
        val matched = when (code) {
            "supernova" -> SecretEggMode.SUPERNOVA
            "djbooth" -> SecretEggMode.DJ_BOOTH
            "69" -> SecretEggMode.PROTOCOL_69
            "normal", "exit" -> if (activeMode != SecretEggMode.NONE) SecretEggMode.NONE else return false
            else -> return false
        }
        val was69 = activeMode == SecretEggMode.PROTOCOL_69
        activate(matched)
        if (matched == SecretEggMode.PROTOCOL_69) {
            onProtocol69Triggered?.invoke()
        } else if (was69) {
            onProtocol69Disabled?.invoke()
        }
        return true
    }

    fun tryBrowserCode(raw: String): Boolean {
        val code = raw.trim().lowercase()
        val matched = when (code) {
            "cosmos", "gala://cosmos" -> SecretEggMode.COSMOS_WARP
            "turntable", "gala://vinyl" -> SecretEggMode.SCRATCH_DECK
            "69" -> SecretEggMode.PROTOCOL_69
            "normal", "exit" -> if (activeMode != SecretEggMode.NONE) SecretEggMode.NONE else return false
            else -> return false
        }
        val was69 = activeMode == SecretEggMode.PROTOCOL_69
        activate(matched)
        if (matched == SecretEggMode.PROTOCOL_69) {
            onProtocol69Triggered?.invoke()
        } else if (was69) {
            onProtocol69Disabled?.invoke()
        }
        return true
    }

    fun syncProtocol69(enabled: Boolean) {
        if (enabled && activeMode != SecretEggMode.PROTOCOL_69) {
            activate(SecretEggMode.PROTOCOL_69)
        } else if (!enabled && activeMode == SecretEggMode.PROTOCOL_69) {
            activate(SecretEggMode.NONE)
        }
    }

    fun activate(mode: SecretEggMode) {
        activeMode = mode
        triggerCount++
    }

    fun clear() {
        val was69 = activeMode == SecretEggMode.PROTOCOL_69
        if (activeMode != SecretEggMode.NONE) {
            activeMode = SecretEggMode.NONE
            triggerCount++
        }
        if (was69) {
            onProtocol69Disabled?.invoke()
        }
    }
}

fun secretEggAtmosphereOverride(mode: SecretEggMode): GalaAtmosphereColors? = when (mode) {
    SecretEggMode.NONE -> null
    SecretEggMode.SUPERNOVA -> GalaAtmosphereColors(
        mode = AtmosphereMode.OLED_NEON,
        backgroundBase = Color(0xFF05030F),
        backgroundTop = Color(0xFF140A2E),
        surfaceCard = Color(0xFF0D0820),
        surfaceElevated = Color(0xFF181038),
        hairline = Color(0x448B5CF6),
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFF8B5CF6),
        glowPrimary = Color(0x668B5CF6),
        glowSecondary = Color(0x5500E5FF),
        textPrimary = Color(0xFFF6F4FF),
        textSecondary = Color(0xFFB9B2DE),
        textTertiary = Color(0xFF72699E)
    )
    SecretEggMode.DJ_BOOTH -> GalaAtmosphereColors(
        mode = AtmosphereMode.OLED_NEON,
        backgroundBase = Color(0xFF07030C),
        backgroundTop = Color(0xFF1F0622),
        surfaceCard = Color(0xFF12071A),
        surfaceElevated = Color(0xFF210C2E),
        hairline = Color(0x4CFF2E93),
        primary = Color(0xFFFF2E93),
        secondary = Color(0xFF00F0FF),
        glowPrimary = Color(0x66FF2E93),
        glowSecondary = Color(0x5500F0FF),
        textPrimary = Color(0xFFFFF4FA),
        textSecondary = Color(0xFFD9AEC7),
        textTertiary = Color(0xFF8E637C)
    )
    SecretEggMode.COSMOS_WARP -> GalaAtmosphereColors(
        mode = AtmosphereMode.OLED_NEON,
        backgroundBase = Color(0xFF02040B),
        backgroundTop = Color(0xFF08142B),
        surfaceCard = Color(0xFF070D1D),
        surfaceElevated = Color(0xFF0E1B36),
        hairline = Color(0x4438BDF8),
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFF818CF8),
        glowPrimary = Color(0x6638BDF8),
        glowSecondary = Color(0x55818CF8),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFF9EC5E6),
        textTertiary = Color(0xFF5D7F9E)
    )
    SecretEggMode.SCRATCH_DECK -> GalaAtmosphereColors(
        mode = AtmosphereMode.VELVET,
        backgroundBase = Color(0xFF06060B),
        backgroundTop = Color(0xFF101322),
        surfaceCard = Color(0xFF0D0F19),
        surfaceElevated = Color(0xFF171A2B),
        hairline = Color(0x4422D3EE),
        primary = Color(0xFF22D3EE),
        secondary = Color(0xFFF43F5E),
        glowPrimary = Color(0x5522D3EE),
        glowSecondary = Color(0x44F43F5E),
        textPrimary = Color(0xFFF5FAFF),
        textSecondary = Color(0xFFA7B8C8),
        textTertiary = Color(0xFF667686)
    )
    SecretEggMode.PROTOCOL_69 -> GalaAtmosphereColors(
        mode = AtmosphereMode.OLED_NEON,
        backgroundBase = Color(0xFF07090C),
        backgroundTop = Color(0xFF1A160B),
        surfaceCard = Color(0xFF101216),
        surfaceElevated = Color(0xFF1B1D22),
        hairline = Color(0x4CF5C451),
        primary = Color(0xFFF5C451),
        secondary = Color(0xFF67E8F9),
        glowPrimary = Color(0x66F5C451),
        glowSecondary = Color(0x4467E8F9),
        textPrimary = Color(0xFFFFFBF0),
        textSecondary = Color(0xFFD6CAA6),
        textTertiary = Color(0xFF8C8163)
    )
}

val LocalSecretEggController = staticCompositionLocalOf<SecretEggController?> { null }
