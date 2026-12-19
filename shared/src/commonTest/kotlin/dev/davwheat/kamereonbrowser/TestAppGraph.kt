package dev.davwheat.kamereonbrowser

import dev.davwheat.kamereonbrowser.data.DisplayPreferencesRepository
import dev.davwheat.kamereonbrowser.data.SessionRepository
import dev.davwheat.kamereonbrowser.data.VehicleRepository
import dev.davwheat.kamereonbrowser.data.impl.vehicle.PinBroker
import dev.davwheat.kamereonbrowser.data.impl.vehicle.VehicleRepositoryImpl
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.DemoBackendFactory
import dev.davwheat.kamereonbrowser.providers.api.PinPrompter
import dev.davwheat.kamereonbrowser.providers.net.CallLog

/**
 * A graph of everything that the app graphs collect, for tests. Each platform's test source set declares the graph,
 * like [AppGraph], because only there can it see the platform's contributions.
 */
internal interface TestAppGraph {
    val sessionRepository: SessionRepository
    val vehicleRepository: VehicleRepository
    val vehicleRepositoryImpl: VehicleRepositoryImpl
    val displayPreferences: DisplayPreferencesRepository
    val accountGateways: Set<AccountGateway>
    val demoBackends: DemoBackendFactory
    val callLog: CallLog
    val pinBroker: PinBroker
    val pinPrompter: PinPrompter
}

/** Creates the graph without reading or writing anything on the device. */
internal expect fun createTestAppGraph(): TestAppGraph
