package com.sentrytx.api.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import software.amazon.awssdk.core.exception.SdkException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns framework-level failures into RFC 9457 problem responses.
 *
 * <p>Spring already emits a {@code ProblemDetail} for these; the override exists to attach
 * a field-to-message map so a caller can see every rejected field in one round trip
 * instead of fixing them one at a time.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** DynamoDB or SQS failed: 503 tells the caller that retrying may work. Details go to the log only. */
    @ExceptionHandler(SdkException.class)
    ProblemDetail handleAwsFailure(SdkException ex) {
        log.error("AWS call failed", ex);
        ProblemDetail body = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        body.setTitle("Service temporarily unavailable");
        body.setDetail("The transaction could not be fully processed. Retry with the same transactionId.");
        return body;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {

        Map<String, String> errors = new LinkedHashMap<>();

        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.merge(
                    fieldError.getField(),
                    defaultMessage(fieldError),
                    (existing, added) -> existing + "; " + added);
        }
        ex.getBindingResult().getGlobalErrors().forEach(globalError ->
                errors.putIfAbsent(globalError.getObjectName(), globalError.getDefaultMessage()));

        ProblemDetail body = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        body.setTitle("Validation failed");
        body.setDetail("The transaction payload was rejected. See 'errors' for details.");
        body.setProperty("errors", errors);

        return ResponseEntity.badRequest().body(body);
    }

    private static String defaultMessage(FieldError fieldError) {
        return fieldError.getDefaultMessage() != null
                ? fieldError.getDefaultMessage()
                : "is invalid";
    }
}
