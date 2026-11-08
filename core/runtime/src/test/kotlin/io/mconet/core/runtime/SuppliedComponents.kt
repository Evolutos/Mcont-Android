// Copyright © 2026 Mcont.

package io.mconet.core.runtime

import io.mconet.core.domain.OpenIdentifier
import io.mconet.testing.FakePayloadDecoder
import io.mconet.testing.FakePayloadEncoder
import io.mconet.testing.FakeTransport

/**
 * Returns SDK defaults for the four roles a successful call must select.
 *
 * The transport script is not invoked. The encoder and decoder ports match the
 * `protocol.request`, `protocol.response`, and `protocol.error` ids used by the
 * test plans. These defaults exist so a test can pass selection and the type
 * check without choosing an interaction or client instance.
 */
internal fun suppliedComponents(): ExecutionComponentSources {
    // Each role has one SDK instance. No integration list is supplied, so the default wins.
    return ExecutionComponentSources(
        sdkPayloadEncoder = FakePayloadEncoder(requestTypeId = OpenIdentifier.of("protocol.request")),
        sdkSuccessPayloadDecoder =
            FakePayloadDecoder(
                OpenIdentifier.of("payload.success"),
                responseTypeId = OpenIdentifier.of("protocol.response"),
            ),
        sdkErrorPayloadDecoder =
            FakePayloadDecoder(
                OpenIdentifier.of("payload.error"),
                responseTypeId = OpenIdentifier.of("protocol.error"),
            ),
        sdkTransport = FakeTransport { _, _ -> error("This test does not send.") },
    )
}
