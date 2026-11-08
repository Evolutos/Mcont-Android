// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Checks generation controls and rejects more than one parameter node.
 *
 * An empty [nodes] list is an omitted configuration and succeeds with null.
 * One node succeeds only when every present field meets the numeric and stop
 * rules. Two or more nodes fail with [ModelInteractionErrorCodes.DUPLICATE_GENERATION_PARAMETERS]
 * before the field rules run. The function does not rewrite a number or fill
 * in a default, and it does not apply a vendor temperature ceiling.
 */
fun validateGenerationParameters(nodes: List<GenerationParameters>): ProcessingResult<GenerationParameters?> {
    // Two nodes are ambiguous even when each node would individually be legal.
    if (nodes.size > 1) {
        return ProcessingResult.Failure(duplicateGenerationParameters())
    }
    val parameters = nodes.singleOrNull() ?: return ProcessingResult.Success(null)
    val error = generationFieldError(parameters)
    if (error != null) {
        return ProcessingResult.Failure(error)
    }
    return ProcessingResult.Success(parameters)
}

/**
 * Returns the first illegal field on [parameters], or null when all present fields are legal.
 */
private fun generationFieldError(parameters: GenerationParameters): ModelInteractionError? {
    // Absent fields are skipped. The first present illegal field is the failure.
    parameters.temperature?.let { temperature ->
        if (!isLegalTemperature(temperature)) {
            return invalidGenerationField(
                TEMPERATURE_OUT_OF_RANGE,
                "Temperature must be a finite number greater than or equal to zero.",
            )
        }
    }
    parameters.topP?.let { topP ->
        if (!isLegalTopP(topP)) {
            return invalidGenerationField(
                TOP_P_OUT_OF_RANGE,
                "Top-p must be a finite number from 0 through 1.",
            )
        }
    }
    parameters.maxOutputTokens?.let { maxOutputTokens ->
        if (!isPositiveSafeInteger(maxOutputTokens)) {
            return invalidGenerationField(
                ModelInteractionErrorCodes.MAX_OUTPUT_TOKENS_OUT_OF_RANGE,
                "Max output tokens must be a positive safe integer.",
            )
        }
    }
    parameters.stop?.let { stop ->
        if (!isLegalStopSequences(stop)) {
            return invalidGenerationField(
                INVALID_STOP_SEQUENCES,
                "Stop sequences must be a non-empty list of non-empty strings.",
            )
        }
    }
    parameters.seed?.let { seed ->
        if (!isSafeInteger(seed)) {
            return invalidGenerationField(
                UNSUPPORTED_SEED,
                "Seed must be a safe integer.",
            )
        }
    }
    return null
}

/**
 * Returns whether [value] is a finite temperature of at least zero.
 *
 * Negative zero is rejected. There is no upper bound.
 */
private fun isLegalTemperature(value: Double): Boolean {
    // Finite excludes NaN and both infinities. Negative zero is not a stable zero.
    return value.isFinite() && !isNegativeZero(value) && value >= 0.0
}

/**
 * Returns whether [value] is a finite nucleus probability in the closed unit interval.
 */
private fun isLegalTopP(value: Double): Boolean {
    // The interval includes 0 and 1. Negative zero is not accepted as zero.
    return value.isFinite() && !isNegativeZero(value) && value >= 0.0 && value <= 1.0
}

/**
 * Returns whether [value] is a safe integer other than negative zero.
 *
 * The integer may be negative. A fraction is not a safe integer.
 */
private fun isSafeInteger(value: Double): Boolean {
    // Values outside the safe-integer span are not exact across JSON numbers.
    if (!value.isFinite() || isNegativeZero(value)) {
        return false
    }
    if (value > MAX_SAFE_INTEGER || value < -MAX_SAFE_INTEGER) {
        return false
    }
    return value == kotlin.math.truncate(value)
}

/**
 * Returns whether [value] is a safe integer greater than zero.
 */
private fun isPositiveSafeInteger(value: Double): Boolean {
    // Zero and negative counts are not an output limit.
    return isSafeInteger(value) && value > 0.0
}

/**
 * Returns whether [stop] contains at least one string and none of them are empty.
 */
private fun isLegalStopSequences(stop: List<String>): Boolean {
    // An empty list is not an omitted list. An empty string cannot mark a stop point.
    if (stop.isEmpty()) {
        return false
    }
    return stop.all { sequence -> sequence.isNotEmpty() }
}

/**
 * Returns whether [value] is negative zero.
 */
private fun isNegativeZero(value: Double): Boolean {
    // Raw bits distinguish negative zero from zero after numeric comparison would not.
    return java.lang.Double.doubleToRawLongBits(value) == java.lang.Double.doubleToRawLongBits(-0.0)
}

/**
 * Returns a validation failure for one generation field.
 */
private fun invalidGenerationField(
    code: String,
    message: String,
): ModelInteractionError {
    // The field value stays out of the message. Category and phase identify a rejected request.
    return ModelInteractionError(
        code = code,
        category = ErrorCategory.invalidRequest,
        phase = InteractionPhase.validation,
        message = message,
    )
}

/**
 * Returns the failure used when generation parameters appear more than once.
 */
private fun duplicateGenerationParameters(): ModelInteractionError {
    // The count is enough. The individual numbers are not copied into the failure.
    return invalidGenerationField(
        ModelInteractionErrorCodes.DUPLICATE_GENERATION_PARAMETERS,
        "Generation parameters were supplied more than once.",
    )
}

/** Largest magnitude that remains a JSON safe integer. */
private const val MAX_SAFE_INTEGER: Double = 9007199254740991.0

/** Temperature that is not a finite number greater than or equal to zero. */
private const val TEMPERATURE_OUT_OF_RANGE: String = "temperature_out_of_range"

/** Top-p that is outside the closed unit interval. */
private const val TOP_P_OUT_OF_RANGE: String = "top_p_out_of_range"

/** Stop list that is empty or contains an empty string. */
private const val INVALID_STOP_SEQUENCES: String = "invalid_stop_sequences"

/** Seed that is not a safe integer. */
private const val UNSUPPORTED_SEED: String = "unsupported_seed"
