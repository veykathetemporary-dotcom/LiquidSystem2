package com.liquidsystem.xposed

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam

/**
 * Modern LSPosed entry point.
 *
 * This first registration stage deliberately performs no hooks. It confirms
 * that LSPosed can load the module in its declared scope before we add
 * narrowly-targeted Samsung System UI hooks.
 */
class LiquidSystemModule : XposedModule() {
    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log(
            Log.INFO,
            TAG,
            "Liquid System module loaded in ${param.processName}; " +
                "framework=$frameworkName, API=$apiVersion"
        )
    }

    private companion object {
        const val TAG = "LiquidSystemXposed"
    }
}
