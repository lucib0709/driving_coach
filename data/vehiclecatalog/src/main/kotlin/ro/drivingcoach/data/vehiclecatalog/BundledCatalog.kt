package ro.drivingcoach.data.vehiclecatalog

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ro.drivingcoach.core.domain.Powertrain
import ro.drivingcoach.core.domain.VehicleDefinition
import ro.drivingcoach.core.domain.VehicleProfileRepository
import java.security.MessageDigest

@Serializable
private data class Seed(
    val id: String,
    val version: Int,
    val make: String,
    val model: String,
    val generation: String?,
    val modelYear: Int?,
    val engine: String?,
    val engineCode: String?,
    val powertrain: String,
    val transmission: String?,
    val verification: String,
    val standardDiscovery: Boolean,
    val verifiedOemSignals: List<String>,
    val notes: String? = null,
)

// The composition root supplies bounded asset bytes on its IO dispatcher.
// This adapter returns definitions only. These files can never grant a diagnostic read.
class BundledCatalog(
    private val files: suspend () -> Map<String, ByteArray>,
) : VehicleProfileRepository {
    override suspend fun catalog(): List<VehicleDefinition> {
        val vehicles =
            files().map { (file, bytes) ->
                require(bytes.size in 1..65536)
                // Profiles are signed local data. Any URL or schema reference could load remote behavior.
                val text = bytes.decodeToString(throwOnInvalidSequence = true)
                require(!text.contains("://") && !text.contains("\$ref") && !text.contains("\\u0000"))
                val seed = Json.decodeFromString<Seed>(text)
                require(file == "${seed.id}.json" && seed.id.matches(Regex("[a-z0-9-]+")))
                require(seed.version > 0 && seed.make.isNotBlank() && seed.model.isNotBlank())
                require(seed.modelYear == null || seed.modelYear in 1886..2100)
                require(seed.standardDiscovery && seed.verifiedOemSignals.isEmpty())
                require(seed.verification == if (seed.id == "generic-obd2") "generic" else "unverified")
                require(seed.powertrain == seed.powertrain.lowercase())
                VehicleDefinition(
                    seed.id,
                    seed.version,
                    sha256(bytes),
                    seed.make,
                    seed.model,
                    seed.generation,
                    seed.modelYear,
                    seed.engine,
                    seed.engineCode,
                    Powertrain.valueOf(seed.powertrain.uppercase()),
                    seed.transmission,
                )
            }
        require(vehicles.count { it.generic } == 1)
        return vehicles.sortedWith(compareBy({ it.generic }, { it.make }, { it.model }, { it.year }, { it.id }))
    }
}

internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
