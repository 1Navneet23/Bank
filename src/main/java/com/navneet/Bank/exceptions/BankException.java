package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public abstract class BankException extends RuntimeException {
    private final ErrorCategory errorCategory;

    protected BankException(ErrorCategory errorCategory, String message) {
        super(message);
        this.errorCategory = errorCategory;
    }
    public ErrorCategory getErrorCategory() {
        return errorCategory;
    }
}
