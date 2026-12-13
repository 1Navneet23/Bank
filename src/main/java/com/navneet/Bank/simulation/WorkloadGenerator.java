package com.navneet.Bank.simulation;

import com.navneet.Bank.dto.TxnRequest;
import com.navneet.Bank.entities.TransactionType;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

@Component
public class WorkloadGenerator {
    private static final int HOT_ACCOUNTS=10;
    public List<TxnRequest> generates(List<UUID>accountIds,int count,int seed){
        if(accountIds.size()<2){
            throw new IllegalArgumentException("Need at least 2 account");
        }
        Random rnd=new Random(seed);
        List<TxnRequest>list=new ArrayList<>(count);
        for(int i=1;i<=count;i++){
            String id=String.format("TXN%08d",i);
            int roll=rnd.nextInt(100);
            if(roll<2 && !list.isEmpty()){
                list.add(list.get(rnd.nextInt(list.size())));
            } else if (roll==2) {
                list.add(new TxnRequest(id, TransactionType.DEPOSIT,null,pick(rnd,accountIds),new BigDecimal("-5.00")));
            }else if(roll==3){
                list.add(new TxnRequest(id, TransactionType.WITHDRAWAL, pick(rnd, accountIds), null,
                        new BigDecimal("99999999.00")));
            }else if(roll<39){
                list.add(new TxnRequest(id, TransactionType.DEPOSIT, null,
                        pick(rnd, accountIds), amount(rnd)));
            } else if (roll < 69) {
                list.add(new TxnRequest(id, TransactionType.WITHDRAWAL, pick(rnd, accountIds), null,
                        amount(rnd)));
            }else {
                UUID from = pick(rnd, accountIds);
                UUID to;
                do {
                    to = pick(rnd, accountIds);
                } while (to.equals(from));
                list.add(new TxnRequest(id, TransactionType.TRANSFER, from, to, amount(rnd)));
            }
        }
        return list;
        }
    private UUID pick(Random rnd, List<UUID> ids) {
        int hot = Math.min(HOT_ACCOUNTS, ids.size());
        return rnd.nextInt(100) < 20 ? ids.get(rnd.nextInt(hot)) : ids.get(rnd.nextInt(ids.size()));
    }
    private BigDecimal amount(Random rnd) {
        return BigDecimal.valueOf(100 + rnd.nextInt(49_901), 2);
    }

}
