package dev.davwheat.kamereonbrowser.providers.nissan

import dev.davwheat.kamereonbrowser.providers.testing.MockServer

internal fun MockServer.nissanHosts() = NissanHosts(
    oneId = url("/oneid/"),
    bff = url("/bff-web/"),
    car = url("/car-adapter/"),
    user = url("/user-adapter/"),
    poll = url("/poll/"),
)
