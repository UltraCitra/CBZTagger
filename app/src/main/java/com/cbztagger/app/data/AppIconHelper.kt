package com.cbztagger.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches between the default color launcher icon and the outline-only monochrome E-Ink launcher icon
 * using `<activity-alias>` entries in AndroidManifest.xml.
 */
object AppIconHelper {
    private const val ALIAS_DEFAULT = "com.cbztagger.app.LauncherDefault"
    private const val ALIAS_EINK = "com.cbztagger.app.LauncherEInk"

    fun syncLauncherIcon(context: Context, eInkMode: Boolean) {
        val pm = context.packageManager
        val pkg = context.packageName
        val defaultComp = ComponentName(pkg, ALIAS_DEFAULT)
        val einkComp = ComponentName(pkg, ALIAS_EINK)

        val desiredDefault = if (eInkMode) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }
        val desiredEInk = if (eInkMode) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }

        val defaultState = pm.getComponentEnabledSetting(defaultComp)
        val einkState = pm.getComponentEnabledSetting(einkComp)
        val isDefaultEffectivelyEnabled = defaultState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            defaultState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val isEInkEffectivelyEnabled = einkState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        // Avoid redundant PackageManager calls when manifest defaults already match desired state
        if (isDefaultEffectivelyEnabled == !eInkMode && isEInkEffectivelyEnabled == eInkMode) {
            return
        }

        // Enable the target alias before disabling the old one so a launcher entry always exists
        if (eInkMode) {
            if (!isEInkEffectivelyEnabled) {
                pm.setComponentEnabledSetting(einkComp, desiredEInk, PackageManager.DONT_KILL_APP)
            }
            if (isDefaultEffectivelyEnabled) {
                pm.setComponentEnabledSetting(defaultComp, desiredDefault, PackageManager.DONT_KILL_APP)
            }
        } else {
            if (!isDefaultEffectivelyEnabled) {
                pm.setComponentEnabledSetting(defaultComp, desiredDefault, PackageManager.DONT_KILL_APP)
            }
            if (isEInkEffectivelyEnabled) {
                pm.setComponentEnabledSetting(einkComp, desiredEInk, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
