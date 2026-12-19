package dev.davwheat.kamereonbrowser.providers.renault

import dev.davwheat.kamereonbrowser.data.model.ClimateTemperatures
import dev.davwheat.kamereonbrowser.data.model.CommandKind
import dev.davwheat.kamereonbrowser.data.model.HornLightsTarget
import dev.davwheat.kamereonbrowser.data.model.VehicleCapabilities

/** How a model starts a charge. */
internal enum class ChargeStartRoute {
    /** `kca` `actions/charging-start` with `start`. */
    CAR_ADAPTER,

    /** `kcm` `charge/start` with `start`. */
    CHARGE_MODULE,

    /** `kcm` `charge/pause-resume` with `resume`. */
    PAUSE_RESUME,

    /**
     * `kcm` `ev/settings` with every charge program switched off. The app doesn't send this: it changes the owner's
     * charge schedule for good, which isn't what **Start charging** says.
     */
    SETTINGS,

    NONE,
}

/** How a model stops a charge. */
internal enum class ChargeStopRoute {
    /** `kca` `actions/charging-start` with `stop`. */
    CAR_ADAPTER,

    /** `kcm` `charge/pause-resume` with `pause`. */
    PAUSE_RESUME,

    NONE,
}

/**
 * The commands that one model accepts. Taken from the per-model endpoint table of renault-api (`kamereon/models.py`,
 * `_VEHICLE_ENDPOINTS`), where its contributors record what each car answered. A model that isn't in the table, or a
 * command that its row doesn't mention, gets the default routes, as renault-api does.
 */
internal data class RenaultModel(
    val climateStart: Boolean = true,
    val climateStop: Boolean = true,
    val chargeStart: ChargeStartRoute = ChargeStartRoute.CAR_ADAPTER,
    val chargeStop: ChargeStopRoute = ChargeStopRoute.CAR_ADAPTER,
    val horn: Boolean = true,
    val lights: Boolean = true,
    val refreshLocation: Boolean = true,
    /** Zoé phase 1 reports `chargingInstantaneousPower` in watts; the others in kilowatts. */
    val reportsPowerInWatts: Boolean = false,
    /** Zoé phase 1 can report `chargingStatus` -1.1 while it charges. */
    val reportsChargingAsUnavailable: Boolean = false,
) {
    fun capabilities(isElectric: Boolean): VehicleCapabilities = VehicleCapabilities(
        commands = buildSet {
            if (climateStart) add(CommandKind.CLIMATE_START)
            if (climateStop) add(CommandKind.CLIMATE_STOP)
            if (isElectric && chargeStart in SENDABLE_STARTS) add(CommandKind.CHARGE_START)
            if (isElectric && chargeStop != ChargeStopRoute.NONE) add(CommandKind.CHARGE_STOP)
            if (horn || lights) add(CommandKind.HORN_LIGHTS)
            if (refreshLocation) add(CommandKind.REFRESH_LOCATION)
        },
        hornLightsTargets = buildSet {
            if (horn) add(HornLightsTarget.HORN)
            if (lights) add(HornLightsTarget.LIGHTS)
        },
        climateTemperatures = CLIMATE_TEMPERATURES,
    )

    companion object {
        // No source gives a range per model; another client offers 17 to 27 °C for every Renault group car.
        val CLIMATE_TEMPERATURES = ClimateTemperatures(17.0, 27.0)

        private val SENDABLE_STARTS = setOf(ChargeStartRoute.CAR_ADAPTER, ChargeStartRoute.CHARGE_MODULE, ChargeStartRoute.PAUSE_RESUME)

        private val NO_CHARGE = RenaultModel(chargeStart = ChargeStartRoute.NONE, chargeStop = ChargeStopRoute.NONE)

        // renault-api, main branch, downloaded on December 19, 2026.
        private val TABLE: Map<String, RenaultModel> = mapOf(
            "A4E1VE" to RenaultModel(chargeStart = ChargeStartRoute.SETTINGS, chargeStop = ChargeStopRoute.NONE),
            "A5E1AE" to RenaultModel(chargeStart = ChargeStartRoute.SETTINGS, chargeStop = ChargeStopRoute.NONE),
            "BD11SL" to RenaultModel(chargeStart = ChargeStartRoute.NONE, horn = false, lights = false),
            "DU31SU" to RenaultModel(horn = false, lights = false),
            "R5E1VE" to RenaultModel(chargeStart = ChargeStartRoute.SETTINGS, chargeStop = ChargeStopRoute.NONE),
            "TWE1VE" to RenaultModel(chargeStop = ChargeStopRoute.NONE),
            "X071VE" to RenaultModel(
                climateStop = false,
                chargeStart = ChargeStartRoute.CHARGE_MODULE,
                chargeStop = ChargeStopRoute.NONE,
                horn = false,
                lights = false,
            ),
            "X101VE" to RenaultModel(reportsPowerInWatts = true, reportsChargingAsUnavailable = true),
            "X102VE" to RenaultModel(chargeStop = ChargeStopRoute.PAUSE_RESUME, horn = false, lights = false),
            "XBG1VE" to RenaultModel(
                chargeStart = ChargeStartRoute.PAUSE_RESUME,
                chargeStop = ChargeStopRoute.PAUSE_RESUME,
                horn = false,
                lights = false,
            ),
            "XBG2VE" to RenaultModel(chargeStart = ChargeStartRoute.SETTINGS, chargeStop = ChargeStopRoute.NONE),
            "XCB1SE" to RenaultModel(chargeStart = ChargeStartRoute.SETTINGS, chargeStop = ChargeStopRoute.NONE),
            "XCB1VE" to RenaultModel(chargeStart = ChargeStartRoute.CHARGE_MODULE, chargeStop = ChargeStopRoute.NONE),
            "XDD1VE" to RenaultModel(chargeStart = ChargeStartRoute.SETTINGS, chargeStop = ChargeStopRoute.NONE),
            "XFB2BK" to RenaultModel(horn = false, lights = false),
            "XFK1EV" to RenaultModel(climateStop = false, chargeStop = ChargeStopRoute.NONE, horn = false, lights = false),
            "XHN1CP" to RenaultModel(chargeStart = ChargeStartRoute.NONE),
            "XHN1ML" to NO_CHARGE.copy(climateStart = false),
            "XHN1SU" to NO_CHARGE.copy(climateStart = false),
            "XJA1VP" to NO_CHARGE.copy(climateStart = false, horn = false, lights = false),
            "XJA2VP" to NO_CHARGE.copy(climateStart = false, horn = false, lights = false),
            "XJB1SU" to NO_CHARGE.copy(horn = false, lights = false),
            "XJB2CP" to NO_CHARGE.copy(climateStart = false),
            "XJB2SU" to NO_CHARGE.copy(climateStart = false),
            "XJF2BI" to NO_CHARGE.copy(climateStart = false, climateStop = false),
        )

        fun of(modelCode: String?): RenaultModel = modelCode?.let(TABLE::get) ?: RenaultModel()
    }
}
