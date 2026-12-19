package dev.davwheat.kamereonbrowser.data.impl.demo

import dev.davwheat.kamereonbrowser.data.impl.InMemorySettingsStore
import dev.davwheat.kamereonbrowser.data.impl.net.CallLog
import dev.davwheat.kamereonbrowser.data.impl.net.Redactor
import dev.davwheat.kamereonbrowser.data.impl.vehicle.CommandFollowUp
import dev.davwheat.kamereonbrowser.data.impl.vehicle.CommandTiming
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import dev.davwheat.kamereonbrowser.data.impl.virtualClock
import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.CommandProgress
import dev.davwheat.kamereonbrowser.data.model.Loadable
import dev.davwheat.kamereonbrowser.data.model.Section
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import kotlin.random.Random
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoBackendTest {
    private val micra = "VNVHTBEV3S0410271"
    private val ze1 = "SJNFAAZE1U6058213"
    private val ze2 = "SJNFAAZE2U7124590"

    private suspend fun TestScope.demoRepository(): Pair<VehicleRepositoryImpl, CallLog> {
        val clock = virtualClock()
        val log = CallLog(Redactor(), clock)
        val repository = VehicleRepositoryImpl(InMemorySettingsStore(), log, clock, backgroundScope, CommandFollowUp.Factory(CommandTiming()))
        repository.attach(DemoBackend(log, clock, backgroundScope, Random(1)))
        repository.refreshVehicles()
        return repository to log
    }

    @Test
    fun `the three cars answer like the real ones`() = runTest {
        val (repository, log) = demoRepository()

        assertEquals(listOf(micra, ze1, ze2), (repository.vehicles.first { it is Loadable.Ready } as Loadable.Ready).value.map { it.vin })
        assertEquals(micra, repository.selectedVin.value)
        listOf(micra, ze1, ze2).forEach { repository.refresh(it) }

        val m = repository.snapshot(micra).value
        val micraBattery = (m.battery as Loadable.Ready).value
        assertEquals(62, micraBattery.levelPercent)
        assertTrue(micraBattery.isCharging)
        assertTrue(micraBattery.remainingMinutes!! > 0)
        assertEquals(Loadable.Unsupported(403), m.chargeLimit)
        assertTrue(m.location is Loadable.Ready)
        assertEquals(6, (m.charges as Loadable.Ready).value.size)

        val z1 = repository.snapshot(ze1).value
        assertEquals(Loadable.Unsupported(403), z1.location)
        assertEquals(179, (z1.battery as Loadable.Ready).value.rangeKm)
        assertEquals(emptyList<Any>(), (z1.charges as Loadable.Ready).value)

        val z2 = repository.snapshot(ze2).value
        assertEquals(80, (z2.chargeLimit as Loadable.Ready).value.stopAtPercent)
        val sessions = (z2.charges as Loadable.Ready).value
        assertEquals(40, sessions.size)
        assertTrue(sessions.all { (it.energyKwh ?: 0.0) > 0 && (it.durationMinutes ?: 0) > 0 })

        val entries = log.entries.value
        assertTrue(entries.size > 15)
        assertTrue(entries.any { it.status == 403 && it.responseBody!!.contains("Access is denied") })
        assertFalse(entries.any { it.maskedUrl.contains(ze2) || it.responseBody.orEmpty().contains(ze2) })
    }

    @Test
    fun `a climate command goes through sending, waiting, and confirmed, and changes the state`() = runTest {
        val (repository, _) = demoRepository()
        repository.refresh(ze2, setOf(Section.CLIMATE))
        val seen = mutableListOf<CommandProgress>()
        backgroundScope.launch {
            repository.commands(ze2).collect { map -> map[CommandKind.CLIMATE_START]?.let { if (seen.lastOrNull() != it) seen += it } }
        }

        val result = repository.send(ze2, VehicleCommand.StartClimate(22))

        testScheduler.runCurrent()
        assertEquals(CommandProgress.Confirmed, result)
        assertEquals(CommandProgress.Sending, seen.first())
        assertTrue(seen[1] is CommandProgress.WaitingForCar)
        assertEquals(CommandProgress.Confirmed, seen.last())
        val climate = (repository.snapshot(ze2).value.climate as Loadable.Ready).value
        assertEquals(ClimateState.ON, climate.state)
        assertEquals(22.0, climate.targetTemperatureC!!, 0.0)
    }

    @Test
    fun `charge limit and charging commands change the state`() = runTest {
        val (repository, _) = demoRepository()

        assertEquals(CommandProgress.Confirmed, repository.send(ze2, VehicleCommand.SetChargeLimit(90)))
        assertEquals(90, (repository.snapshot(ze2).value.chargeLimit as Loadable.Ready).value.stopAtPercent)

        assertEquals(CommandProgress.Confirmed, repository.send(ze2, VehicleCommand.StartCharge))
        assertTrue((repository.snapshot(ze2).value.battery as Loadable.Ready).value.isCharging)

        assertEquals(CommandProgress.Confirmed, repository.send(micra, VehicleCommand.StopCharge))
        assertFalse((repository.snapshot(micra).value.battery as Loadable.Ready).value.isCharging)
    }

    @Test
    fun `refused commands fail`() = runTest {
        val (repository, _) = demoRepository()

        val unplugged = repository.send(ze1, VehicleCommand.StartCharge)
        assertTrue(unplugged is CommandProgress.Failed)

        val noLimit = repository.send(micra, VehicleCommand.SetChargeLimit(80)) as CommandProgress.Failed
        assertEquals(403, noLimit.error.status)
    }

    @Test
    fun `a battery refresh is confirmed by a newer reading`() = runTest {
        val (repository, _) = demoRepository()
        repository.refresh(micra, setOf(Section.BATTERY))
        val before = (repository.snapshot(micra).value.battery as Loadable.Ready).value

        assertEquals(CommandProgress.Confirmed, repository.send(micra, VehicleCommand.RefreshBattery))

        val after = (repository.snapshot(micra).value.battery as Loadable.Ready).value
        assertTrue(after.updatedAt!!.isAfter(before.updatedAt))
        assertTrue(after.levelPercent!! >= before.levelPercent!!)
    }
}
