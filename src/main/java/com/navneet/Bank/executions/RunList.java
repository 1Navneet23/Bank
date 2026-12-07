package com.navneet.Bank.executions;

public record RunList(int worker,int total,int successful,int rejected,int failed,long millis) {
    public double tps(){
        return millis==0?0:total*1000.0/worker;
    }
}
