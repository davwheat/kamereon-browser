package dev.davwheat.kamereonbrowser.shell

import dev.davwheat.kamereonbrowser.car.api.CarFeature
import dev.davwheat.kamereonbrowser.charge.api.ChargeFeature
import dev.davwheat.kamereonbrowser.climate.api.ClimateFeature
import dev.davwheat.kamereonbrowser.inspector.api.InspectorFeature
import dev.davwheat.kamereonbrowser.signin.api.SignInFeature
import javax.inject.Inject

class Features @Inject constructor(
    val signIn: SignInFeature,
    val car: CarFeature,
    val charge: ChargeFeature,
    val climate: ClimateFeature,
    val inspector: InspectorFeature,
)
