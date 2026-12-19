package dev.davwheat.kamereonbrowser.providers.demo

import dev.davwheat.kamereonbrowser.data.model.ClimateState
import dev.davwheat.kamereonbrowser.data.model.Vehicle
import dev.davwheat.kamereonbrowser.data.model.VehicleCommand
import dev.davwheat.kamereonbrowser.providers.api.ActionState
import dev.davwheat.kamereonbrowser.providers.api.ApiException
import dev.davwheat.kamereonbrowser.providers.net.CallLog
import dev.davwheat.kamereonbrowser.providers.net.Redactor
import dev.davwheat.kamereonbrowser.providers.testing.virtualClock
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

// The vehicle repository's handling of these answers, such as a 403 becoming Unsupported, is tested in :data:impl.
internal class DemoBackendTest {
    private val micra = "VNVHTBEV3S0410271"
    private val ze1 = "SJNFAAZE1U6058213"
    private val ze2 = "SJNFAAZE2U7124590"

    private class Demo(val backend: DemoBackend, val log: CallLog, val cars: Map<String, Vehicle>)

    private suspend fun TestScope.demo(): Demo {
        val clock = virtualClock()
        val log = CallLog(Redactor(emptySet()), clock)
        val backend = DemoBackend(log, clock, backgroundScope, Random(1))
        return Demo(backend, log, backend.vehicles().associateBy { it.vin })
    }

    /** Polls the action status as the app does, until the car has acted on the command. */
    private suspend fun Demo.finish(vin: String, command: VehicleCommand): ActionState {
        val car = cars.getValue(vin)
        val actionId = backend.send(car, command)!!
        while (true) {
            val state = backend.actionStatus(car, actionId)
            if (state != ActionState.InProgress) return state
            delay(1_000)
        }
    }

    private suspend fun refusalStatus(read: suspend () -> Any?): Int? = assertFailsWith<ApiException> { read() }.status

    @Test
    fun `the three cars answer like the real ones`() = runTest {
        val demo = demo()
        val backend = demo.backend
        val (m, z1, z2) = listOf(micra, ze1, ze2).map(demo.cars::getValue)

        assertEquals(listOf(micra, ze1, ze2), backend.vehicles().map { it.vin })

        val micraBattery = backend.battery(m)
        assertEquals(62, micraBattery.levelPercent)
        assertTrue(micraBattery.isCharging)
        assertTrue(micraBattery.remainingMinutes!! > 0)
        assertEquals(403, refusalStatus { backend.chargeLimit(m) })
        backend.location(m)
        assertEquals(6, backend.charges(m).size)

        assertEquals(403, refusalStatus { backend.location(z1) })
        assertEquals(179, backend.battery(z1).rangeKm)
        assertEquals(emptyList(), backend.charges(z1))

        assertEquals(80, backend.chargeLimit(z2).stopAtPercent)
        val sessions = backend.charges(z2)
        assertEquals(40, sessions.size)
        assertTrue(sessions.all { (it.energyKwh ?: 0.0) > 0 && (it.durationMinutes ?: 0) > 0 })
        listOf(m, z1, z2).forEach { car ->
            backend.cockpit(car)
            backend.climate(car)
        }

        val entries = demo.log.entries.value
        assertTrue(entries.size > 15)
        assertTrue(entries.any { it.status == 403 && it.responseBody!!.contains("Access is denied") })
        assertFalse(entries.any { it.maskedUrl.contains(ze2) || it.responseBody.orEmpty().contains(ze2) })
    }

    @Test
    fun `a climate command is in progress until the car acts and then changes the state`() = runTest {
        val demo = demo()
        val car = demo.cars.getValue(ze2)
        val actionId = demo.backend.send(car, VehicleCommand.StartClimate(22))!!

        assertEquals(ActionState.InProgress, demo.backend.actionStatus(car, actionId))
        delay(10_000)
        assertEquals(ActionState.Succeeded, demo.backend.actionStatus(car, actionId))

        val climate = demo.backend.climate(car)
        assertEquals(ClimateState.ON, climate.state)
        assertEquals(22.0, climate.targetTemperatureC!!, 0.0)
    }

    @Test
    fun `charge limit and charging commands change the state`() = runTest {
        val demo = demo()
        val backend = demo.backend

        assertEquals(ActionState.Succeeded, demo.finish(ze2, VehicleCommand.SetChargeLimit(90)))
        assertEquals(90, backend.chargeLimit(demo.cars.getValue(ze2)).stopAtPercent)

        assertEquals(ActionState.Succeeded, demo.finish(ze2, VehicleCommand.StartCharge))
        assertTrue(backend.battery(demo.cars.getValue(ze2)).isCharging)

        assertEquals(ActionState.Succeeded, demo.finish(micra, VehicleCommand.StopCharge))
        assertFalse(backend.battery(demo.cars.getValue(micra)).isCharging)
    }

    @Test
    fun `refused commands fail`() = runTest {
        val demo = demo()

        val unplugged = demo.finish(ze1, VehicleCommand.StartCharge)
        assertTrue(unplugged is ActionState.Failed)

        assertEquals(403, refusalStatus { demo.backend.send(demo.cars.getValue(micra), VehicleCommand.SetChargeLimit(80)) })
    }

    @Test
    fun `a battery refresh is confirmed by a newer reading`() = runTest {
        val demo = demo()
        val car = demo.cars.getValue(micra)
        val before = demo.backend.battery(car)

        assertEquals(ActionState.Succeeded, demo.finish(micra, VehicleCommand.RefreshBattery))

        val after = demo.backend.battery(car)
        assertTrue(after.updatedAt!! > before.updatedAt!!)
        assertTrue(after.levelPercent!! >= before.levelPercent!!)
    }
}
