package org.example.ebankbot.credit;

import java.math.BigDecimal;

public interface CreditGateway {

    record Reply(boolean success, String message) {
    }

    Reply link(long chatId, String code);

    Reply submit(long chatId, BigDecimal amount, int months);

    Reply list(long chatId);
}
