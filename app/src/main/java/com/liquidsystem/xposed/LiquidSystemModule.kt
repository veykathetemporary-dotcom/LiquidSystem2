package com.liquidsystem.xposed

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

/**
 * Modern LSPosed entry point.
 *
 * Current stage: read-only Now Bar probe in System UI, the AOD service and FaceWidget.
 * It logs class and member names and never changes app behaviour or visuals.
 */
class LiquidSystemModule : XposedModule() {
    private val probe by lazy { NowBarProbe(this) }

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log(
            Log.INFO,
            TAG,
            "Liquid System module loaded in ${param.processName}; " +
                "framework=$frameworkName, API=$apiVersion"
        )
    }

    override fun onPackageReady(param: PackageReadyParam) {
        try {
            probe.onPackageReady(param)
        } catch (error: Throwable) {
            log(Log.ERROR, TAG, "probe failed for ${param.packageName}: ${error.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "LiquidSystemXposed"
    }
}
