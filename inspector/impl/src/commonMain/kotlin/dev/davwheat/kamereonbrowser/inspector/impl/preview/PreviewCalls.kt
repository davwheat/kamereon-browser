package dev.davwheat.kamereonbrowser.inspector.impl.preview

import dev.davwheat.kamereonbrowser.data.model.ApiCall
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val now: Instant = Instant.parse("2026-12-19T10:00:00Z")

private const val VIN = "VF1•••••••••••••1234"
private const val CAR_HOST = "alliance-platform-caradapter-prod.apps.eu2.kamereon.io"
private const val BFF_HOST = "nci-bff-web-prod.apps.eu2.kamereon.io"

internal val PreviewBatteryCall = ApiCall(
    id = 1,
    at = now - 40.seconds,
    method = "GET",
    maskedUrl = "/bff-web/v3/cars/$VIN/battery-status?canGen=C1A_HS%20EVO",
    host = BFF_HOST,
    status = 200,
    durationMs = 412,
    responseBody = """
        {
          "data": {
            "type": "Car",
            "id": "$VIN",
            "attributes": {
              "batteryLevel": 62,
              "batteryAutonomy": 148,
              "plugStatus": "UNPLUGGED",
              "chargingStatus": 0.0,
              "lastUpdateTime": "2026-12-19T09:41:12Z",
              "chargingRemainingTime": null,
              "charging": false
            }
          }
        }
    """.trimIndent(),
    failure = null,
)

internal val PreviewForbiddenCall = ApiCall(
    id = 2,
    at = now - 95.seconds,
    method = "GET",
    maskedUrl = "/bff-web/v1/cars/$VIN/minimum-charge-limit",
    host = BFF_HOST,
    status = 403,
    durationMs = 188,
    responseBody = """
        {
          "errors": [
            {
              "status": "Forbidden",
              "code": "403",
              "title": "security.access",
              "detail": "Access is denied for this resource"
            }
          ]
        }
    """.trimIndent(),
    failure = null,
)

internal val PreviewNetworkFailureCall = ApiCall(
    id = 3,
    at = now - 210.seconds,
    method = "GET",
    maskedUrl = "/car-adapter/v1/cars/$VIN/location",
    host = CAR_HOST,
    status = null,
    durationMs = 10_004,
    responseBody = null,
    failure = "Unable to resolve host \"$CAR_HOST\": no address associated with hostname",
)

internal val PreviewCommandCall = ApiCall(
    id = 4,
    at = now - 400.seconds,
    method = "POST",
    maskedUrl = "/car-adapter/v1/cars/$VIN/actions/hvac-start",
    host = CAR_HOST,
    status = 200,
    durationMs = 932,
    responseBody = """{"data":{"type":"HvacStart","id":"a1b2c3"}}""",
    failure = null,
)

internal val PreviewCalls = listOf(
    PreviewBatteryCall,
    PreviewForbiddenCall,
    PreviewNetworkFailureCall,
    PreviewCommandCall,
    ApiCall(
        id = 5,
        at = now - 3_700.seconds,
        method = "GET",
        maskedUrl = "/bff-web/v1/users/•••••/vehicle",
        host = BFF_HOST,
        status = 200,
        durationMs = 301,
        responseBody = "[]",
        failure = null,
    ),
)
