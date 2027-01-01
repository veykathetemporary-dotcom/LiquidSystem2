package com.liquidsystem.xposed

import android.os.Build
import android.util.Log
import android.view.View
import com.liquidsystem.nowbar.NowBarKeys
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

/**
 * Modern LSPosed entry point.
 *
 * In System UI and Samsung's Always On Display app it installs one hook, on views being attached to a window, and hands the Now Bar
 * ones to [NowBarController]. Nothing is changed until the user turns the integration on.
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

    override fun onPackageReady(param: PackageReadyParam) {
        val aod = param.packageName == NowBarKeys.AOD
        if ((param.packageName != NowBarKeys.SYSTEM_UI && !aod) || !param.isFirstPackage) return
        if (Build.VERSION.SDK_INT < 33) return // the glass shader needs Android 13
        try {
            val controller = NowBarController(if (aod) NowBarKeys.AOD_SUFFIX else "") { priority, message, error ->
                if (error == null) log(priority, TAG, message) else log(priority, TAG, message, error)
            }
            val attach = View::class.java.getDeclaredMethod("onAttachedToWindow")
            hook(attach)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    (chain.thisObject as? View)?.let { controller.onViewAttached(it) }
                    result
                }
            log(Log.INFO, TAG, "Now Bar hook installed")
        } catch (error: Throwable) {
            log(Log.ERROR, TAG, "Now Bar hook could not be installed", error)
        }
    }

    private companion object {
        const val TAG = "LiquidSystemXposed"
    }
}
