package ro.drivingcoach.core.application

import ro.drivingcoach.core.domain.VehicleDefinition
import ro.drivingcoach.core.domain.VehicleProfileRepository

class LoadGarage(
    private val repository: VehicleProfileRepository,
) {
    suspend operator fun invoke(): List<VehicleDefinition> = repository.catalog()
}
