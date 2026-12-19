package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway
import dev.davwheat.kamereonbrowser.providers.api.Restored
import dev.davwheat.kamereonbrowser.providers.api.SessionHooks
import dev.davwheat.kamereonbrowser.providers.api.SignInStep
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class GatewayDirectoryTest {
    private class Gateway(override val brands: List<Brand>) : AccountGateway {
        override suspend fun signIn(brand: Brand, email: String, password: String, hooks: SessionHooks): SignInStep = error("unused")

        override suspend fun restore(stored: StoredSession, hooks: SessionHooks): Restored = error("unused")
    }

    private val nissan = Gateway(listOf(Brand.NISSAN))
    private val renault = Gateway(listOf(Brand.ALPINE, Brand.DACIA, Brand.RENAULT))
    private val hyundai = Gateway(listOf(Brand.HYUNDAI))

    @Test
    fun `offers the brands in their declaration order whatever the order of the gateways`() {
        val directory = GatewayDirectory(linkedSetOf(hyundai, renault, nissan))

        assertEquals(listOf(Brand.NISSAN, Brand.RENAULT, Brand.DACIA, Brand.ALPINE, Brand.HYUNDAI), directory.brands)
        assertSame(renault, directory.forBrand(Brand.DACIA))
        assertEquals(null, directory.forBrand(Brand.DEMO))
    }

    @Test
    fun `a brand without a gateway stops the app at launch`() {
        val failure = assertFailsWith<IllegalStateException> { GatewayDirectory(setOf(nissan, renault)) }

        assertContains(failure.message!!, "no gateway signs in to HYUNDAI")
    }

    @Test
    fun `two gateways for one brand stop the app at launch`() {
        val failure = assertFailsWith<IllegalStateException> {
            GatewayDirectory(setOf(nissan, renault, hyundai, Gateway(listOf(Brand.HYUNDAI))))
        }

        assertContains(failure.message!!, "all sign in to HYUNDAI")
    }

    @Test
    fun `a gateway that claims the demo stops the app at launch`() {
        val failure = assertFailsWith<IllegalStateException> {
            GatewayDirectory(setOf(nissan, renault, hyundai, Gateway(listOf(Brand.DEMO))))
        }

        assertContains(failure.message!!, "the demo has no sign-in")
    }
}
