package com.navneet.Bank.controllers;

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
    public ResponseEntity<ErrorBody>notFound(AccountNotFoundException e){
        return ResponseEntity.status(404).body(new ErrorBody("NOT_FOUND",e.getMessage()));

    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorBody> badRequest(IllegalArgumentException e) {
        return ResponseEntity.status(400).body(new ErrorBody("BAD_REQUEST", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorBody> unreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.status(400).body(new ErrorBody("BAD_REQUEST", "Malformed request body"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorBody> badValue(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.status(400)
                .body(new ErrorBody("BAD_REQUEST", "Invalid value for '" + e.getName() + "'"));
    }

    /** The only place this can happen is creating a customer with a contact that already exists. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorBody> conflict(DataIntegrityViolationException e) {
        return ResponseEntity.status(409)
                .body(new ErrorBody("CONFLICT", "This contact number is already registered"));
    }
}
