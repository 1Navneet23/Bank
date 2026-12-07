package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public class AccountInactiveException extends BankException{
    public AccountInactiveException(String message){
        super(ErrorCategory.ACCOUNT_INACTIVE,message);
    }
}
