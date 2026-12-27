package org.example.statementservice.source;

import java.time.YearMonth;
import java.util.List;

public interface OperationSource {
    /** Comptes ayant au moins une opération dans le mois, avec ces opérations. */
    List<AccountMonth> accountsWithOperations(YearMonth month);
}
