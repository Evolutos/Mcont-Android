// Copyright © 2026 Mcont.

package io.mconet.testing

/**
 * Scans text for one plaintext secret.
 *
 * [assertAbsent] fails when [secret] occurs in [carrier]. The failure text
 * does not include the secret or the carrier. A carrier that contains only the
 * redaction marker is not treated as a disclosure of [secret].
 */
object SecretScanner {
    /**
     * Fails when [secret] occurs in [carrier].
     *
     * @throws IllegalArgumentException when [secret] is empty.
     * @throws IllegalStateException when [carrier] contains [secret].
     */
    fun assertAbsent(
        secret: String,
        carrier: String,
    ) {
        // An empty secret would match every carrier, so it is not a scan.
        require(secret.isNotEmpty()) {
            "The secret must be non-empty."
        }
        // The redaction marker does not contain the caller's plaintext, so it does not match.
        if (carrier.contains(secret)) {
            error("Secret detected in an inspected carrier.")
        }
    }
}
