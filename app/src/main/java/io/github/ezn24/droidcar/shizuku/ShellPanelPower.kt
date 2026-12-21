package io.github.ezn24.droidcar.shizuku

import android.annotation.SuppressLint
import android.os.Build
import android.os.IBinder
import android.view.SurfaceControl

/**
 * Hardware-level power off/on of the physical main display inside the Shizuku shell UserService.
 * Uses SurfaceFlinger's `setDisplayPowerMode` directly so the system stays awake without locking.
 */
internal class ShellPanelPower(
    private val fileLog: (String) -> Unit,
) {
    private val displayControlClass: Class<*>? by lazy {
        try {
            val factory = Class.forName("com.android.internal.os.ClassLoaderFactory")
            val create =
                factory.getDeclaredMethod(
                    "createClassLoader",
                    String::class.java,
                    String::class.java,
                    String::class.java,
                    ClassLoader::class.java,
                    Integer.TYPE,
                    java.lang.Boolean.TYPE,
                    String::class.java,
                )
            val classpath = System.getenv("SYSTEMSERVERCLASSPATH")
            if (classpath.isNullOrEmpty()) {
                fileLog("SYSTEMSERVERCLASSPATH is empty - cannot load DisplayControl")
                return@lazy null
            }
            val loader =
                create.invoke(
                    null,
                    classpath,
                    null,
                    null,
                    ClassLoader.getSystemClassLoader(),
                    0,
                    true,
                    null,
                ) as ClassLoader
            val cls = loader.loadClass("com.android.server.display.DisplayControl")
            registerAndroidServersLibrary(cls)
            fileLog("DisplayControl ready")
            cls
        } catch (t: Throwable) {
            fileLog("DisplayControl load failed (SDK ${Build.VERSION.SDK_INT}): $t")
            null
        }
    }

    fun setPanelPower(
        on: Boolean,
        powerModeNormal: Int,
        powerModeOff: Int,
    ): Boolean {
        val token =
            physicalDisplayToken() ?: run {
                fileLog("setPanelPower($on) failed: no entry point gave the built-in display token")
                return false
            }
        val mode = if (on) powerModeNormal else powerModeOff
        return try {
            Class
                .forName("android.view.SurfaceControl")
                .getMethod("setDisplayPowerMode", IBinder::class.java, Integer.TYPE)
                .invoke(null, token, mode)
            true
        } catch (t: Throwable) {
            fileLog("setPanelPower($on) failed: $t")
            false
        }
    }

    @SuppressLint("BlockedPrivateApi")
    @Suppress("DEPRECATION")
    private fun physicalDisplayToken(): IBinder? {
        runCatching {
            val sc = SurfaceControl::class.java
            (sc.getDeclaredMethod("getInternalDisplayToken").invoke(null) as? IBinder)?.let {
                fileLog("token via getInternalDisplayToken")
                return it
            }
        }.onFailure { fileLog("getInternalDisplayToken entry failed: ${it.message}") }
        displayControlClass?.let { cls ->
            runCatching {
                val ids = cls.getMethod("getPhysicalDisplayIds").invoke(null) as LongArray
                val id = ids.firstOrNull() ?: return@runCatching
                (cls.getMethod("getPhysicalDisplayToken", Long::class.javaPrimitiveType!!).invoke(null, id) as? IBinder)?.let {
                    fileLog("token via DisplayControl id=$id")
                    return it
                }
            }.onFailure { fileLog("DisplayControl token entry failed: ${it.message}") }
        }
        runCatching {
            val sc = SurfaceControl::class.java
            val ids = sc.getDeclaredMethod("getPhysicalDisplayIds").invoke(null) as LongArray
            val id = ids.firstOrNull() ?: return@runCatching
            (sc.getDeclaredMethod("getPhysicalDisplayToken", Long::class.javaPrimitiveType).invoke(null, id) as? IBinder)?.let {
                fileLog("token via SurfaceControl.getPhysicalDisplayToken id=$id")
                return it
            }
        }.onFailure { fileLog("getPhysicalDisplayToken entry failed: ${it.message}") }
        return null
    }

    @SuppressLint("BlockedPrivateApi")
    private fun registerAndroidServersLibrary(cls: Class<*>) {
        val loadLibrary0 =
            Runtime::class.java.getDeclaredMethod("loadLibrary0", Class::class.java, String::class.java)
        loadLibrary0.isAccessible = true
        loadLibrary0.invoke(Runtime.getRuntime(), cls, "android_servers")
    }
}
