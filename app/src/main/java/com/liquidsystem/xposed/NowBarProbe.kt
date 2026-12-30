package com.liquidsystem.xposed

import android.util.Log
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import java.lang.reflect.Modifier

/**
 * Read-only reconnaissance for One UI Now Bar classes.
 *
 * It hooks constructors of known Now Bar card views and writes their class,
 * field and method names to logcat under [TAG], once per class per process.
 * It never changes arguments, return values or view state. Use it to find the
 * real obfuscated names on a given firmware before any visual hook is written.
 *
 * Read the output with:  su -c "logcat -d -s LiquidNowBarProbe"
 */
internal class NowBarProbe(private val module: XposedModule) {

    private val logged = HashSet<String>()

    fun onPackageReady(param: PackageReadyParam) {
        val pkg = param.packageName
        val loader = param.classLoader
        when (pkg) {
            SYSTEMUI_PACKAGE -> probeClasses(loader, SYSTEMUI_CANDIDATES, "systemui")
            AOD_PACKAGE, FACEWIDGET_PACKAGE -> probeClasses(loader, FACEWIDGET_CANDIDATES, pkg)
            else -> return
        }
    }

    private fun probeClasses(loader: ClassLoader, names: List<String>, source: String) {
        for (name in names) {
            try {
                val cls = Class.forName(name, false, loader)
                report("present [$source] $name")
                dumpMembers(cls)
                hookConstructors(cls)
            } catch (_: ClassNotFoundException) {
                report("absent  [$source] $name")
            } catch (error: Throwable) {
                report("error   [$source] $name: ${error.javaClass.simpleName}: ${error.message}")
            }
        }
    }

    private fun dumpMembers(cls: Class<*>) {
        if (!logged.add("members:" + cls.name)) return
        val fields = cls.declaredFields.joinToString { "${it.type.simpleName} ${it.name}" }
        val methods = cls.declaredMethods.joinToString { it.name }
        val supers = cls.superclass?.name ?: "none"
        chunked("${cls.name} extends $supers")
        chunked("  fields: $fields")
        chunked("  methods: $methods")
    }

    private fun hookConstructors(cls: Class<*>) {
        if (!logged.add("hooks:" + cls.name)) return
        for (ctor in cls.declaredConstructors) {
            try {
                module.hook(ctor).intercept { chain ->
                    if (logged.add("ctor:" + cls.name + ":" + chain.executable.parameterCount)) {
                        report("constructed ${cls.name} (${ctor.parameterCount} params)")
                    }
                    chain.proceed()
                }
            } catch (error: Throwable) {
                report("hook failed ${cls.name}: ${error.javaClass.simpleName}")
            }
        }
    }

    private fun report(msg: String) {
        module.log(Log.INFO, TAG, msg)
    }

    /** logcat truncates long lines, so split long dumps into chunks. */
    private fun chunked(msg: String) {
        msg.chunked(CHUNK).forEach { report(it) }
    }

    internal companion object {
        const val TAG = "LiquidNowBarProbe"
        const val SYSTEMUI_PACKAGE = "com.android.systemui"
        const val AOD_PACKAGE = "com.samsung.android.app.aodservice"
        const val FACEWIDGET_PACKAGE = "com.samsung.android.app.facewidget"
        private const val CHUNK = 3500

        val SYSTEMUI_CANDIDATES = listOf(
            "com.android.systemui.plugins.keyguardstatusview.NowBarItem",
        )

        val FACEWIDGET_CANDIDATES = listOf(
            "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView",
            "com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView",
            "com.samsung.android.app.facewidget.presentation.NowBarBriefCardView",
            "com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView",
            "com.samsung.android.app.facewidget.presentation.NowBarCallCardView",
            "com.samsung.android.app.facewidget.presentation.NowBarCardGradientView",
            "com.samsung.android.app.facewidget.utils.NowBarCardStackView",
        )
    }
}
