package org.example.analyticsservice.stream;

import java.math.BigDecimal;

/** Indicateurs d'un compte pour une journée. */
public record DailyStats(long count, BigDecimal debitTotal, BigDecimal creditTotal) {
    public static final DailyStats EMPTY = new DailyStats(0, BigDecimal.ZERO, BigDecimal.ZERO);

    public DailyStats add(OperationEvent event) {
        boolean debit = "DEBIT".equals(event.type());
        return new DailyStats(count + 1,
                debit ? debitTotal.add(event.amount()) : debitTotal,
                debit ? creditTotal : creditTotal.add(event.amount()));
    }

    public DailyStats plus(DailyStats other) {
        return new DailyStats(count + other.count, debitTotal.add(other.debitTotal), creditTotal.add(other.creditTotal));
    }
}
