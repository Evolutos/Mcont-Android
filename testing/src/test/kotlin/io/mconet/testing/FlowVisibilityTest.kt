package io.mconet.testing

import kotlinx.coroutines.flow.Flow

internal class FlowVisibilityTest {
    fun acceptsFlow(flow: Flow<String>): Flow<String> = flow
}
