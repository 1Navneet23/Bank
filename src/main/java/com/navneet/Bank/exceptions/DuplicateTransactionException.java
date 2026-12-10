package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public class DuplicateTransactionException extends BankException{
    public DuplicateTransactionException(String message){
        super(ErrorCategory.DUPLICATE_TRANSACTION,message);
    }
}
