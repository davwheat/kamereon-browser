package dev.davwheat.kamereonbrowser.providers.api

/**
 * What one car group's servers send that must never reach the call log. Each car group's module contributes its rules
 * to the app graph with `@IntoSet`, and the call log applies every group's rules, together with masks for VINs, email
 * addresses, and JWTs, to every call.
 *
 * Names are compared in lower case, so write them in lower case.
 */
public class RedactionRules(
    /** JSON keys whose values are replaced wherever they appear in a body. */
    public val secretKeys: Set<String> = emptySet(),
    /** Query parameters whose values are replaced. */
    public val secretQueryParameters: Set<String> = emptySet(),
    /** Path segments that name a person, an account, or a car, recognised by the segment before them. */
    public val identifierPaths: List<IdentifierPath> = emptyList(),
)

/** Redacts the path segment after each [parent] segment, when [isIdentifier] accepts it. */
public class IdentifierPath(
    public val parent: String,
    public val isIdentifier: (segment: String) -> Boolean = { true },
)
