// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Returns a failure when two declarations use the same function name.
 *
 * Comparison uses the identifier text exactly, including case. The first
 * repeated name produces the failure. A list whose names are all different
 * returns null, including an empty list. Schema objects and descriptions are
 * not compared.
 */
fun duplicateToolDeclaration(declarations: List<ToolDeclaration>): ModelInteractionError? {
    // Names already seen are the selection keys the model would have to choose between.
    val seen = HashSet<OpenIdentifier>()
    for (declaration in declarations) {
        if (!seen.add(declaration.name)) {
            // A second declaration with the same name makes the selection ambiguous.
            return ModelInteractionError(
                code = ModelInteractionErrorCodes.DUPLICATE_TOOL_DECLARATION,
                category = ErrorCategory.invalidRequest,
                phase = InteractionPhase.validation,
                message = "Each declared function name can appear only once.",
            )
        }
    }
    return null
}
