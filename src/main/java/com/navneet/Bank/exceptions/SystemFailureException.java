package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public class SystemFailureException extends BankException{
    public SystemFailureException(String message){
        super(ErrorCategory.SYSTEM_FAILURE,message);
    }
}
