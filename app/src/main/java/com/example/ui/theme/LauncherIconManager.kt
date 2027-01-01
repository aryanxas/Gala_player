package com.example.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.example.R

enum class LauncherIconStyle(
    val id: String,
    val label: String,
    val aliasClassName: String,
    @DrawableRes val previewRes: Int
) {
    GLASS_G(
        id = "GLASS_G",
        label = "Gala G",
        aliasClassName = "com.example.MainActivityGlass",
        previewRes = R.drawable.ic_gala_browser_g
    ),
    SILVER_G(
        id = "SILVER_G",
        label = "Silver G",
        aliasClassName = "com.example.MainActivitySilver",
        previewRes = R.drawable.gala_logo_silver_g
    );

    companion object {
        fun fromId(id: String?): LauncherIconStyle =
            entries.firstOrNull { it.id == id } ?: GLASS_G
    }
}

object LauncherIconManager {
    fun applyStyle(context: Context, selected: LauncherIconStyle) {
        val pm = context.packageManager
        val pkg = context.packageName
        LauncherIconStyle.entries.forEach { style ->
            val component = ComponentName(pkg, style.aliasClassName)
            val newState = if (style == selected) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (pm.getComponentEnabledSetting(component) != newState) {
                pm.setComponentEnabledSetting(
                    component,
                    newState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
