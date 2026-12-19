package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.providers.api.AccountGateway

/**
 * Finds the gateway that signs in to each brand. Throws at construction, so at launch, when a brand has no gateway or
 * more than one: a car group's module that forgets to contribute its gateway, or two that claim one brand, can't ship.
 */
internal class GatewayDirectory(gateways: Set<AccountGateway>) {
    private val byBrand: Map<Brand, AccountGateway>

    /** In [Brand]'s declaration order, because a set of contributions has no order of its own. */
    val brands: List<Brand>

    init {
        val claims = Brand.entries.associateWith { brand -> gateways.filter { brand in it.brands } }
        val problems = claims.mapNotNull { (brand, owners) ->
            when {
                brand == Brand.DEMO -> if (owners.isEmpty()) null else "the demo has no sign-in, but ${owners.describe()} claim it"
                owners.isEmpty() -> "no gateway signs in to ${brand.name}"
                owners.size > 1 -> "${owners.describe()} all sign in to ${brand.name}"
                else -> null
            }
        }
        check(problems.isEmpty()) {
            "Each brand except the demo needs exactly one AccountGateway contributed to the app graph: ${problems.joinToString("; ")}"
        }
        byBrand = claims.filterKeys { it != Brand.DEMO }.mapValues { it.value.single() }
        brands = Brand.entries.filter { it in byBrand }
    }

    fun forBrand(brand: Brand): AccountGateway? = byBrand[brand]

    private fun List<AccountGateway>.describe() = joinToString { it::class.simpleName ?: "an anonymous gateway" }
}
