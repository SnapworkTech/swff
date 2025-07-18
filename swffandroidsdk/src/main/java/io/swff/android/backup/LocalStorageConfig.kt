package io.swff.android.backup

import io.swff.android.SwffConfig

data class LocalStorageConfig(
    val enabled: Boolean = true,
    val dir: String? = null
) {
    fun newBuilder(parent: SwffConfig.Builder): Builder = Builder(
        parent = parent,
        enabled = enabled,
        dir = dir
    )

    class Builder(
        val parent: SwffConfig.Builder,
        var enabled: Boolean,
        var dir: String?
    ) {
        fun build(): LocalStorageConfig {
            return LocalStorageConfig(
                enabled = enabled,
                dir = dir
            )
        }

        fun enabled(enabled: Boolean): SwffConfig.Builder {
            this.enabled = enabled
            return parent
        }

        fun dir(dir: String): SwffConfig.Builder {
            this.dir = dir
            return parent
        }
    }
}