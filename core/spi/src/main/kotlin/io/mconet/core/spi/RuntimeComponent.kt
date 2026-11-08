// Copyright © 2026 Mcont.

package io.mconet.core.spi

/**
 * A runtime component identified by its descriptor.
 *
 * The interface exposes only [descriptor]. It does not execute the component,
 * choose among candidates, or supply a default implementation.
 */
interface RuntimeComponent {
    /**
     * Identity, source, and optional ports of this component.
     */
    val descriptor: ComponentDescriptor
}
