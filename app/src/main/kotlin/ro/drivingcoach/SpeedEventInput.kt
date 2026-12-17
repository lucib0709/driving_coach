package ro.drivingcoach

import ro.drivingcoach.core.analytics.StandardSpeedAnalysis
import ro.drivingcoach.core.application.SessionAnalysis
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.MountState
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry

internal class SpeedEventInput(
    private val analysis: StandardSpeedAnalysis,
    private val mount: MountInput,
) : SessionAnalysis {
    override val mountState get() = mount.state

    private var tracedMount: MountState? = null
    private var eligibleAt: Long? = null

    override fun accept(observation: Observation): List<DrivingEvent> {
        eligibleAt = null
        val sample = observation.telemetry as? Telemetry.Sample ?: return emptyList()
        mount.accept(sample, observation.quality == "qualified")
        if (sample.signal != Signal.SPEED || sample.origin != Origin.STANDARD_OBD) return emptyList()
        val value = sample.reading as? Reading.Measured
        val sent = observation.sent?.nanos
        if (value == null || sent == null || observation.quality != "qualified") {
            reset()
            return emptyList()
        }
        val events = analysis.accept(sent + (sample.at.nanos - sent) / 2, value.value)
        if (analysis.acceptedMotion) eligibleAt = sample.at.nanos
        return events
    }

    override fun traceQuality(observation: Observation): String? {
        val sample = observation.telemetry as? Telemetry.Sample ?: return null
        if (sample.signal != Signal.PHONE_ACCEL_Z || sample.reading !is Reading.Measured || tracedMount == mountState) return null
        tracedMount = mountState
        val stage = mountState.name.lowercase().replace('_', '-')
        return "${observation.quality ?: "measured"}-$stage"
    }

    override fun usedForAnalysis(observation: Observation): Boolean = eligibleAt == observation.telemetry.at.nanos

    override fun finish(): List<DrivingEvent> = analysis.finish()

    override fun reset() {
        analysis.reset()
        mount.reset()
    }
}
