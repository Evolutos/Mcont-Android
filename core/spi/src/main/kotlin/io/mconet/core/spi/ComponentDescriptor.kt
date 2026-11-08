// Copyright © 2026 Mcont.

package io.mconet.core.spi

import io.mconet.core.domain.OpenIdentifier

/**
 * Identity and ports of one runtime component.
 *
 * [source] is `builtin`, `plugin`, or `application`. [capabilities] is a
 * snapshot, so duplicate identifiers collapse. [requestTypeId] and
 * [responseTypeId] are absent when null. The descriptor does not load the
 * component or check that a port matches a payload.
 */
class ComponentDescriptor private constructor(
    val name: String,
    val version: String,
    val capabilities: Set<OpenIdentifier>,
    val source: String,
    val requestTypeId: OpenIdentifier?,
    val responseTypeId: OpenIdentifier?,
) {
    init {
        // The source vocabulary is closed. Other text is not a component origin.
        require(source == BUILTIN || source == PLUGIN || source == APPLICATION) {
            "The component source is not builtin, plugin, or application."
        }
    }

    /**
     * Compares the name, version, capabilities, source, and ports.
     */
    override fun equals(other: Any?): Boolean {
        // Capability order is not significant. A missing port matches only another missing port.
        if (other !is ComponentDescriptor) {
            return false
        }
        return name == other.name &&
            version == other.version &&
            capabilities == other.capabilities &&
            source == other.source &&
            requestTypeId == other.requestTypeId &&
            responseTypeId == other.responseTypeId
    }

    /**
     * Hashes the name, version, capabilities, source, and ports.
     */
    override fun hashCode(): Int {
        // The hash follows the same fields as equality.
        return java.util.Objects.hash(name, version, capabilities, source, requestTypeId, responseTypeId)
    }

    /**
     * Returns the identity, capabilities, source, and ports.
     */
    override fun toString(): String {
        // The description does not include a payload or a credential.
        return "ComponentDescriptor(name=$name, version=$version, capabilities=$capabilities, " +
            "source=$source, requestTypeId=$requestTypeId, responseTypeId=$responseTypeId)"
    }

    /**
     * Builds one component descriptor.
     */
    companion object {
        /** A component shipped with the SDK. */
        const val BUILTIN: String = "builtin"

        /** A component supplied by a plugin. */
        const val PLUGIN: String = "plugin"

        /** A component supplied by the application. */
        const val APPLICATION: String = "application"

        /**
         * Returns a descriptor that snapshots [capabilities].
         *
         * [name] and [version] are stored without trimming. A null port means
         * that port was omitted.
         *
         * @throws IllegalArgumentException when [source] is not [BUILTIN],
         * [PLUGIN], or [APPLICATION].
         */
        operator fun invoke(
            name: String,
            version: String,
            capabilities: Set<OpenIdentifier>,
            source: String,
            requestTypeId: OpenIdentifier? = null,
            responseTypeId: OpenIdentifier? = null,
        ): ComponentDescriptor {
            // copyOf detaches the capability set from a set the caller can still modify.
            return ComponentDescriptor(
                name,
                version,
                java.util.Set.copyOf(capabilities),
                source,
                requestTypeId,
                responseTypeId,
            )
        }
    }
}
