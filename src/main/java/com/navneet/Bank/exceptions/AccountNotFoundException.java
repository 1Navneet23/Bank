package com.navneet.Bank.exceptions;

import com.navneet.Bank.entities.ErrorCategory;

public class AccountNotFoundException extends BankException{
    public AccountNotFoundException(String message){
        super(ErrorCategory.ACCOUNT_NOT_FOUND,message);
    }
}
