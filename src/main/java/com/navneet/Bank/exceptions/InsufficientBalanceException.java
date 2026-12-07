package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public class InsufficientBalanceException extends BankException{
    public InsufficientBalanceException(String message){
        super(ErrorCategory.INSUFFICIENT_BALANCE,message);
    }
}
