package com.navneet.Bank.util;

import java.util.UUID;

public final class LogMask {
    private LogMask(){}
    public static String account(UUID id){
        if(id==null)return "-";
        String s=id.toString();
        return "****"+s.substring(s.length()-4);
    }
}
