// Copyright © 2026 Mcont.

package io.mconet.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Checks that the stable failure codes exist and are unique.
 */
class ModelInteractionErrorCodesTest {
    /**
     * Requires the constant set to be exactly the shared failure vocabulary.
     */
    @Test
    fun storesTheStableFailureCodes() {
        // The vocabulary is exactly these strings, with no duplicate spelling.
        assertEquals(EXPECTED_CODES, ACTUAL_CODES.toSet())
        assertEquals(EXPECTED_CODES.size, ACTUAL_CODES.size)
    }
}

/**
 * Codes exposed by [ModelInteractionErrorCodes], in one list so duplicates remain visible.
 */
private val ACTUAL_CODES: List<String> =
    listOf(
        ModelInteractionErrorCodes.AMBIGUOUS_AUTHORIZATION_HANDLER,
        ModelInteractionErrorCodes.AMBIGUOUS_COMPONENT_SELECTION,
        ModelInteractionErrorCodes.AMBIGUOUS_FINISH_REASON,
        ModelInteractionErrorCodes.AMBIGUOUS_MODEL_INTEGRATION,
        ModelInteractionErrorCodes.ARTIFACT_REFERENCE_NOT_FOUND,
        ModelInteractionErrorCodes.ARTIFACT_SOURCE_UNREADABLE,
        ModelInteractionErrorCodes.ARTIFACT_TOO_LARGE,
        ModelInteractionErrorCodes.AUTHORIZATION_HANDLER_NOT_FOUND,
        ModelInteractionErrorCodes.CANCELLED,
        ModelInteractionErrorCodes.CLIENT_CLOSED,
        ModelInteractionErrorCodes.COMPONENT_NOT_FOUND,
        ModelInteractionErrorCodes.COMPONENT_TYPE_MISMATCH,
        ModelInteractionErrorCodes.DESERIALIZATION,
        ModelInteractionErrorCodes.DUPLICATE_ARTIFACT_ID,
        ModelInteractionErrorCodes.DUPLICATE_CHOICE_INDEX,
        ModelInteractionErrorCodes.DUPLICATE_GENERATION_PARAMETERS,
        ModelInteractionErrorCodes.DUPLICATE_TOOL_DECLARATION,
        ModelInteractionErrorCodes.EMPTY_PROTOCOL_MESSAGES,
        ModelInteractionErrorCodes.INVALID_API_KEY,
        ModelInteractionErrorCodes.INVALID_COMPATIBILITY_POLICY,
        ModelInteractionErrorCodes.INVALID_COMPONENT_CONFIGURATION,
        ModelInteractionErrorCodes.INVALID_COMPONENT_TYPE_CONTRACT,
        ModelInteractionErrorCodes.INVALID_ERROR_TYPE,
        ModelInteractionErrorCodes.INVALID_FINISH_REASON,
        ModelInteractionErrorCodes.INVALID_HTTP_STATUS,
        ModelInteractionErrorCodes.INVALID_IMAGE_CONTENT,
        ModelInteractionErrorCodes.INVALID_MESSAGE_DOCUMENT,
        ModelInteractionErrorCodes.INVALID_MESSAGE_ENTRY,
        ModelInteractionErrorCodes.INVALID_MODEL_NAME,
        ModelInteractionErrorCodes.INVALID_PARSED_RESPONSE,
        ModelInteractionErrorCodes.INVALID_RESPONSE_BODY,
        ModelInteractionErrorCodes.INVALID_RESPONSE_PAYLOAD,
        ModelInteractionErrorCodes.INVALID_RESPONSE_TYPE,
        ModelInteractionErrorCodes.MAX_OUTPUT_TOKENS_OUT_OF_RANGE,
        ModelInteractionErrorCodes.MISSING_AUTHORIZATION,
        ModelInteractionErrorCodes.MISSING_CONVERSATION_INPUT,
        ModelInteractionErrorCodes.MISSING_ERROR_DECODER,
        ModelInteractionErrorCodes.MISSING_MODEL_INTEGRATION,
        ModelInteractionErrorCodes.MISSING_SERVER_STREAM_READER,
        ModelInteractionErrorCodes.MISSING_SERVICE_ENDPOINT,
        ModelInteractionErrorCodes.MISSING_SUCCESS_DECODER,
        ModelInteractionErrorCodes.MISSING_TOOL_CALL_ID,
        ModelInteractionErrorCodes.RESPONSE_BODY_TOO_LARGE,
        ModelInteractionErrorCodes.SERIALIZATION,
        ModelInteractionErrorCodes.SERVICE_ACCESS_INCOMPLETE,
        ModelInteractionErrorCodes.SERVICE_AUTHENTICATION_FAILED,
        ModelInteractionErrorCodes.STREAM_ALREADY_CONSUMED,
        ModelInteractionErrorCodes.STREAM_SERVICE_ERROR,
        ModelInteractionErrorCodes.STREAMING_FRAME_TOO_LARGE,
        ModelInteractionErrorCodes.TRANSPORT_FAILED,
        ModelInteractionErrorCodes.UNCLASSIFIED_SERVICE_ERROR,
        ModelInteractionErrorCodes.UNEXPECTED_TOOL_CALL,
        ModelInteractionErrorCodes.UNEXPECTED_TRANSPORT_OUTCOME,
        ModelInteractionErrorCodes.UNREFERENCED_ARTIFACT,
        ModelInteractionErrorCodes.UNSUPPORTED_ARTIFACT_SOURCE,
        ModelInteractionErrorCodes.UNSUPPORTED_BODY_SIGNING,
        ModelInteractionErrorCodes.UNSUPPORTED_CAPABILITY,
        ModelInteractionErrorCodes.UNSUPPORTED_INTERACTION_MODE,
        ModelInteractionErrorCodes.UNSUPPORTED_MESSAGE_CONTENT,
        ModelInteractionErrorCodes.UNSUPPORTED_MODE,
        ModelInteractionErrorCodes.UNSUPPORTED_MODEL_INTEGRATION,
        ModelInteractionErrorCodes.UNSUPPORTED_PROTOCOL,
        ModelInteractionErrorCodes.UNSUPPORTED_TASK,
        ModelInteractionErrorCodes.UNSUPPORTED_TASK_NODE,
    )

/**
 * Failure codes shared by the SDK.
 *
 * The set is the expected vocabulary. It includes an HTTP status that cannot
 * be classified and does not include a platform-specific fetch status.
 */
private val EXPECTED_CODES: Set<String> =
    setOf(
        "ambiguous_authorization_handler",
        "ambiguous_component_selection",
        "ambiguous_finish_reason",
        "ambiguous_model_integration",
        "artifact_reference_not_found",
        "artifact_source_unreadable",
        "artifact_too_large",
        "authorization_handler_not_found",
        "cancelled",
        "client_closed",
        "component_not_found",
        "component_type_mismatch",
        "deserialization",
        "duplicate_artifact_id",
        "duplicate_choice_index",
        "duplicate_generation_parameters",
        "duplicate_tool_declaration",
        "empty_protocol_messages",
        "invalid_api_key",
        "invalid_compatibility_policy",
        "invalid_component_configuration",
        "invalid_component_type_contract",
        "invalid_error_type",
        "invalid_finish_reason",
        "invalid_http_status",
        "invalid_image_content",
        "invalid_message_document",
        "invalid_message_entry",
        "invalid_model_name",
        "invalid_parsed_response",
        "invalid_response_body",
        "invalid_response_payload",
        "invalid_response_type",
        "max_output_tokens_out_of_range",
        "missing_authorization",
        "missing_conversation_input",
        "missing_error_decoder",
        "missing_model_integration",
        "missing_server_stream_reader",
        "missing_service_endpoint",
        "missing_success_decoder",
        "missing_tool_call_id",
        "response_body_too_large",
        "serialization",
        "service_access_incomplete",
        "service_authentication_failed",
        "stream_already_consumed",
        "stream_service_error",
        "streaming_frame_too_large",
        "transport_failed",
        "unclassified_service_error",
        "unexpected_tool_call",
        "unexpected_transport_outcome",
        "unreferenced_artifact",
        "unsupported_artifact_source",
        "unsupported_body_signing",
        "unsupported_capability",
        "unsupported_interaction_mode",
        "unsupported_message_content",
        "unsupported_mode",
        "unsupported_model_integration",
        "unsupported_protocol",
        "unsupported_task",
        "unsupported_task_node",
    )
