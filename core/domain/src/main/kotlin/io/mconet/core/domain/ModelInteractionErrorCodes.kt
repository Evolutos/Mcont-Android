// Copyright © 2026 Mcont.

package io.mconet.core.domain

/**
 * Stable failure codes for a model interaction.
 *
 * The text of each constant is the code stored on a [ModelInteractionError]
 * or a [Diagnostic]. Defining a code does not detect the failure or send a
 * request. HTTP status numbers are not codes; an HTTP status that cannot be
 * classified uses [INVALID_HTTP_STATUS].
 */
object ModelInteractionErrorCodes {
    /** More than one model integration could handle the request. */
    const val AMBIGUOUS_MODEL_INTEGRATION: String = "ambiguous_model_integration"

    /** More than one component could be selected for one role. */
    const val AMBIGUOUS_COMPONENT_SELECTION: String = "ambiguous_component_selection"

    /** More than one authorization handler supports the description. */
    const val AMBIGUOUS_AUTHORIZATION_HANDLER: String = "ambiguous_authorization_handler"

    /** Choices in one response do not share a finish reason. */
    const val AMBIGUOUS_FINISH_REASON: String = "ambiguous_finish_reason"

    /** An artifact reference does not match a supplied artifact. */
    const val ARTIFACT_REFERENCE_NOT_FOUND: String = "artifact_reference_not_found"

    /** An artifact exceeds the accepted byte size. */
    const val ARTIFACT_TOO_LARGE: String = "artifact_too_large"

    /** An artifact source could not be read. */
    const val ARTIFACT_SOURCE_UNREADABLE: String = "artifact_source_unreadable"

    /** The selected component does not provide a required capability. */
    const val UNSUPPORTED_CAPABILITY: String = "unsupported_capability"

    /** The authorization description has no matching handler. */
    const val AUTHORIZATION_HANDLER_NOT_FOUND: String = "authorization_handler_not_found"

    /** The interaction was cancelled. */
    const val CANCELLED: String = "cancelled"

    /** The client is closed and cannot start another interaction. */
    const val CLIENT_CLOSED: String = "client_closed"

    /** The selected component's type contract is invalid. */
    const val INVALID_COMPONENT_TYPE_CONTRACT: String = "invalid_component_type_contract"

    /** A component is configured in a way that cannot be used. */
    const val INVALID_COMPONENT_CONFIGURATION: String = "invalid_component_configuration"

    /** A component does not have the type required by its role. */
    const val COMPONENT_TYPE_MISMATCH: String = "component_type_mismatch"

    /** A required component is absent. */
    const val COMPONENT_NOT_FOUND: String = "component_not_found"

    /** A payload or message could not be deserialized. */
    const val DESERIALIZATION: String = "deserialization"

    /** Two artifacts use the same identifier. */
    const val DUPLICATE_ARTIFACT_ID: String = "duplicate_artifact_id"

    /** Two choices use the same index. */
    const val DUPLICATE_CHOICE_INDEX: String = "duplicate_choice_index"

    /** Generation parameters were supplied more than once. */
    const val DUPLICATE_GENERATION_PARAMETERS: String = "duplicate_generation_parameters"

    /** Two tool declarations use the same name. */
    const val DUPLICATE_TOOL_DECLARATION: String = "duplicate_tool_declaration"

    /** The protocol message list is empty. */
    const val EMPTY_PROTOCOL_MESSAGES: String = "empty_protocol_messages"

    /** The compatibility policy cannot be used. */
    const val INVALID_COMPATIBILITY_POLICY: String = "invalid_compatibility_policy"

    /** The error payload does not have the expected type. */
    const val INVALID_ERROR_TYPE: String = "invalid_error_type"

    /** A finish reason is not a legal identifier. */
    const val INVALID_FINISH_REASON: String = "invalid_finish_reason"

    /** An HTTP status cannot be classified. */
    const val INVALID_HTTP_STATUS: String = "invalid_http_status"

    /** Image content is not usable. */
    const val INVALID_IMAGE_CONTENT: String = "invalid_image_content"

    /** A message document is not usable. */
    const val INVALID_MESSAGE_DOCUMENT: String = "invalid_message_document"

    /** A message entry is not usable. */
    const val INVALID_MESSAGE_ENTRY: String = "invalid_message_entry"

    /** The model name is not usable. */
    const val INVALID_MODEL_NAME: String = "invalid_model_name"

    /** The parsed response is not usable. */
    const val INVALID_PARSED_RESPONSE: String = "invalid_parsed_response"

    /** The response body is not usable. */
    const val INVALID_RESPONSE_BODY: String = "invalid_response_body"

    /** The response payload is not usable. */
    const val INVALID_RESPONSE_PAYLOAD: String = "invalid_response_payload"

    /** The response type is not the type required by the plan. */
    const val INVALID_RESPONSE_TYPE: String = "invalid_response_type"

    /** The API key was rejected. */
    const val INVALID_API_KEY: String = "invalid_api_key"

    /** The requested output-token limit is outside the accepted range. */
    const val MAX_OUTPUT_TOKENS_OUT_OF_RANGE: String = "max_output_tokens_out_of_range"

    /** The service access does not include authorization. */
    const val MISSING_AUTHORIZATION: String = "missing_authorization"

    /** The request does not include conversation input. */
    const val MISSING_CONVERSATION_INPUT: String = "missing_conversation_input"

    /** No error decoder is available. */
    const val MISSING_ERROR_DECODER: String = "missing_error_decoder"

    /** No model integration is available. */
    const val MISSING_MODEL_INTEGRATION: String = "missing_model_integration"

    /** No server-stream reader is available. */
    const val MISSING_SERVER_STREAM_READER: String = "missing_server_stream_reader"

    /** The service access does not include an endpoint. */
    const val MISSING_SERVICE_ENDPOINT: String = "missing_service_endpoint"

    /** No success decoder is available. */
    const val MISSING_SUCCESS_DECODER: String = "missing_success_decoder"

    /** A tool call does not include an identifier. */
    const val MISSING_TOOL_CALL_ID: String = "missing_tool_call_id"

    /** A response body exceeds the accepted size. */
    const val RESPONSE_BODY_TOO_LARGE: String = "response_body_too_large"

    /** A payload could not be serialized. */
    const val SERIALIZATION: String = "serialization"

    /** The service rejected authentication. */
    const val SERVICE_AUTHENTICATION_FAILED: String = "service_authentication_failed"

    /** Merged service access is still incomplete. */
    const val SERVICE_ACCESS_INCOMPLETE: String = "service_access_incomplete"

    /** A streaming frame exceeds the accepted size. */
    const val STREAMING_FRAME_TOO_LARGE: String = "streaming_frame_too_large"

    /** A text stream was collected more than once. */
    const val STREAM_ALREADY_CONSUMED: String = "stream_already_consumed"

    /** A streaming response reported a service error. */
    const val STREAM_SERVICE_ERROR: String = "stream_service_error"

    /** Transport failed before a usable response was available. */
    const val TRANSPORT_FAILED: String = "transport_failed"

    /** A service error did not match a more specific failure. */
    const val UNCLASSIFIED_SERVICE_ERROR: String = "unclassified_service_error"

    /** The transport outcome is not one this interaction can handle. */
    const val UNEXPECTED_TRANSPORT_OUTCOME: String = "unexpected_transport_outcome"

    /** A tool call was not expected in this message. */
    const val UNEXPECTED_TOOL_CALL: String = "unexpected_tool_call"

    /** An artifact was supplied but never referenced. */
    const val UNREFERENCED_ARTIFACT: String = "unreferenced_artifact"

    /** The artifact source is not a supported image source. */
    const val UNSUPPORTED_ARTIFACT_SOURCE: String = "unsupported_artifact_source"

    /** The plan asks for body signing, which is not performed. */
    const val UNSUPPORTED_BODY_SIGNING: String = "unsupported_body_signing"

    /** The interaction mode cannot be executed. */
    const val UNSUPPORTED_INTERACTION_MODE: String = "unsupported_interaction_mode"

    /** Message content is outside the supported content. */
    const val UNSUPPORTED_MESSAGE_CONTENT: String = "unsupported_message_content"

    /** The selected model integration does not support the request. */
    const val UNSUPPORTED_MODEL_INTEGRATION: String = "unsupported_model_integration"

    /** The mode is not supported. */
    const val UNSUPPORTED_MODE: String = "unsupported_mode"

    /** The protocol is not supported. */
    const val UNSUPPORTED_PROTOCOL: String = "unsupported_protocol"

    /** The task is not supported. */
    const val UNSUPPORTED_TASK: String = "unsupported_task"

    /** A task node is outside the supported nodes. */
    const val UNSUPPORTED_TASK_NODE: String = "unsupported_task_node"
}
