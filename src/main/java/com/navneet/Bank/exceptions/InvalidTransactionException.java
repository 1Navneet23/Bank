package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public class InvalidTransactionException extends BankException{
    public InvalidTransactionException(String message){
        super(ErrorCategory.INVALID_TRANSACTION,message);
    }
}
