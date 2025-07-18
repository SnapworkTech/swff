package io.swff.android.data


data class Toggle(
    val name: String,
    val enabled: Boolean,
    val impressionData: Boolean = false,
    val variant: Variant = Variant(name = "disabled")
)
