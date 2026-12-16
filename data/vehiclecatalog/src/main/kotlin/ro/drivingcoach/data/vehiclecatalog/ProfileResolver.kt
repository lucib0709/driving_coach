package ro.drivingcoach.data.vehiclecatalog

import ro.drivingcoach.core.domain.ConfirmedVariant
import ro.drivingcoach.core.domain.ProfileMatch
import ro.drivingcoach.core.domain.ProfileResolution
import ro.drivingcoach.core.domain.ReviewedVariant
import ro.drivingcoach.core.domain.VehicleDefinition

// This selects a discovery profile only. It never grants access to OEM signals.
class ProfileResolver(
    private val catalog: List<VehicleDefinition>,
) {
    private val generic = catalog.single { it.generic }

    fun resolve(
        selectedId: String,
        confirmed: ConfirmedVariant?,
        reviewed: List<ReviewedVariant> = emptyList(),
    ): ProfileResolution {
        val selected = catalog.singleOrNull { it.id == selectedId } ?: generic
        val fallback = ProfileResolution(selected, generic, ProfileMatch.GENERIC)
        if (selected.generic || confirmed == null || confirmed.engineCode.isBlank() || confirmed.market.isBlank()) return fallback
        val variants =
            reviewed.filter {
                it.profile.id == selected.id &&
                    it.profile.revision == selected.revision &&
                    it.profile.digest == selected.digest &&
                    it.variant.engineCode == confirmed.engineCode &&
                    it.variant.market == confirmed.market &&
                    it.variant.modelYear == confirmed.modelYear
            }
        if (!confirmed.ecuRevision.isNullOrBlank() && variants.any { it.variant.ecuRevision == confirmed.ecuRevision }) {
            return ProfileResolution(selected, selected, ProfileMatch.CONFIRMED_ECU)
        }
        if (variants.any { it.variant.ecuRevision == null }) {
            return ProfileResolution(selected, selected, ProfileMatch.EXACT_VARIANT)
        }
        if (selected.generation != null && selected.year == confirmed.modelYear) {
            return ProfileResolution(selected, selected, ProfileMatch.GENERATION)
        }
        return fallback
    }
}
