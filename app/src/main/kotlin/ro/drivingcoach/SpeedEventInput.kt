package ro.drivingcoach

import ro.drivingcoach.core.analytics.StandardSpeedAnalysis
import ro.drivingcoach.core.application.SessionAnalysis
import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry

internal class SpeedEventInput(
    private val analysis: StandardSpeedAnalysis,
) : SessionAnalysis {
    override fun accept(observation: Observation): List<DrivingEvent> {
        val sample = observation.telemetry as? Telemetry.Sample ?: return emptyList()
        if (sample.signal != Signal.SPEED || sample.origin != Origin.STANDARD_OBD) return emptyList()
        val value = sample.reading as? Reading.Measured
        val sent = observation.sent?.nanos
        if (value == null || sent == null || observation.quality != "qualified") {
            reset()
            return emptyList()
        }
        return analysis.accept(sent + (sample.at.nanos - sent) / 2, value.value)
    }

    override fun finish(): List<DrivingEvent> = analysis.finish()

    override fun reset() = analysis.reset()
}
