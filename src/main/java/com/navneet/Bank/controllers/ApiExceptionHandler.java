package com.navneet.Bank.controllers;

import com.navneet.Bank.dto.Api;
import com.navneet.Bank.exceptions.AccountNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<Api.ErrorBody>notFound(AccountNotFoundException e){
        return ResponseEntity.status(404).body(new Api.ErrorBody("NOT_FOUND",e.getMessage()));

    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Api.ErrorBody> badRequest(IllegalArgumentException e) {
        return ResponseEntity.status(400).body(new Api.ErrorBody("BAD_REQUEST", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Api.ErrorBody> unreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.status(400).body(new Api.ErrorBody("BAD_REQUEST", "Malformed request body"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Api.ErrorBody> badValue(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.status(400)
                .body(new Api.ErrorBody("BAD_REQUEST", "Invalid value for '" + e.getName() + "'"));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Api.ErrorBody> conflict(DataIntegrityViolationException e) {
        return ResponseEntity.status(409)
                .body(new Api.ErrorBody("CONFLICT", "This contact number is already registered"));
    }
}
