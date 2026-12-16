package ro.drivingcoach.core.domain

enum class Powertrain { DIESEL, PETROL, HYBRID, ELECTRIC, UNKNOWN }

data class VehicleDefinition(
    val id: String,
    val revision: Int,
    val digest: String,
    val make: String,
    val model: String,
    val generation: String?,
    val year: Int?,
    val engine: String?,
    val engineCode: String?,
    val powertrain: Powertrain,
    val transmission: String?,
) {
    val generic: Boolean get() = id == "generic-obd2"
}

interface VehicleProfileRepository {
    suspend fun catalog(): List<VehicleDefinition>
}
