package ro.drivingcoach.core.domain

// The selected catalog identity is preserved even if discovery must fall back to generic.
data class ProfileResolution(
    val vehicle: VehicleDefinition,
    val discovery: VehicleDefinition,
    val match: ProfileMatch,
)

enum class ProfileMatch { CONFIRMED_ECU, EXACT_VARIANT, GENERATION, GENERIC }

data class ConfirmedVariant(
    val market: String,
    val engineCode: String,
    val modelYear: Int,
    val ecuRevision: String? = null,
)

data class ReviewedVariant(
    val profile: VehicleDefinition,
    val variant: ConfirmedVariant,
)
