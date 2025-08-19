package io.swff.android.logger

import android.util.Log
import io.swff.android.Utils
import io.swff.android.SwffConfig

object Logger {

    private val staticDebugLevel: Int
        get() = SwffConfig.debugLevel

    fun v(tag: String, message: String) {
        if (staticDebugLevel >= SwffConfig.LogLevel.VERBOSE.intValue()) {
            Log.v(Utils.SWFF_LOG_TAG + "-" + tag, message)
        }
    }

    fun v(tag: String, message: String?, t: Throwable?) {
        if (staticDebugLevel >= SwffConfig.LogLevel.VERBOSE.intValue()) {
            Log.v(Utils.SWFF_LOG_TAG + "-" + tag, message, t)
        }
    }

    fun d(tag: String, message: String) {
        if (staticDebugLevel >= SwffConfig.LogLevel.DEBUG.intValue()) {
            Log.d(Utils.SWFF_LOG_TAG + "-" + tag, message)
        }
    }

    fun d(tag: String, message: String?, t: Throwable?) {
        if (staticDebugLevel >= SwffConfig.LogLevel.DEBUG.intValue()) {
            Log.d(Utils.SWFF_LOG_TAG + "-" + tag, message, t)
        }
    }

    fun i(tag: String, message: String) {
        if (staticDebugLevel >= SwffConfig.LogLevel.INFO.intValue()) {
            Log.i(Utils.SWFF_LOG_TAG + "-" + tag, message)
        }
    }

    fun i(tag: String, message: String?, t: Throwable?) {
        if (staticDebugLevel >= SwffConfig.LogLevel.INFO.intValue()) {
            Log.i(Utils.SWFF_LOG_TAG + "-" + tag, message, t)
        }
    }

    fun w(tag: String, message: String) {
        if (staticDebugLevel >= SwffConfig.LogLevel.WARN.intValue()) {
            Log.w(Utils.SWFF_LOG_TAG + "-" + tag, message)
        }
    }

    fun w(tag: String, message: String?, t: Throwable?) {
        if (staticDebugLevel >= SwffConfig.LogLevel.WARN.intValue()) {
            Log.w(Utils.SWFF_LOG_TAG + "-" + tag, message, t)
        }
    }

    fun e(tag: String, message: String) {
        if (staticDebugLevel >= SwffConfig.LogLevel.ERROR.intValue()) {
            Log.e(Utils.SWFF_LOG_TAG + "-" + tag, message)
        }
    }

    fun e(tag: String, message: String?, t: Throwable?) {
        if (staticDebugLevel >= SwffConfig.LogLevel.ERROR.intValue()) {
            Log.e(Utils.SWFF_LOG_TAG + "-" + tag, message, t)
        }
    }
}

