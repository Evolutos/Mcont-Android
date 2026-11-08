// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * Checks that a task descriptor keeps its type identifier.
 */
class TaskDescriptorTest {
    /**
     * Stores the task type without rewriting its case.
     */
    @Test
    fun storesTheTaskType() {
        val descriptor = TaskDescriptor(OpenIdentifier.of("conversation.generate"))

        // The type is the identifier itself. A different case is a different task family.
        assertEquals(OpenIdentifier.of("conversation.generate"), descriptor.type)
        assertNotEquals(descriptor, TaskDescriptor(OpenIdentifier.of("Conversation.generate")))
    }
}
