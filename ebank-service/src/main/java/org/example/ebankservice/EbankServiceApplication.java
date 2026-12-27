package org.example.ebankservice;

import org.example.ebankservice.dto.NewOperation;
import org.example.ebankservice.entities.BankAccount;
import org.example.ebankservice.entities.OperationType;
import org.example.ebankservice.repository.BankAccountRepository;
import org.example.ebankservice.service.EbankService;
import org.example.ebankservice.service.OperationService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Random;

@SpringBootApplication
@EnableFeignClients
public class EbankServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EbankServiceApplication.class, args);
    }

    /**
     * Données fictives, créées une seule fois (la base est conservée sur disque) :
     * deux comptes par client et des opérations réparties sur les trois derniers mois, pour les relevés.
     * Ces opérations anciennes ne passent pas par Kafka : le tableau de bord en direct montre les nouvelles.
     */
    @Bean
    @Profile("!test")
    CommandLineRunner commandLineRunner(EbankService ebankService, OperationService operations, BankAccountRepository accounts) {
        return args -> {
            if (accounts.count() > 0) {
                return;
            }
            Random random = new Random(42);
            Instant start = Instant.now().minus(95, ChronoUnit.DAYS);
            for (long customer = 1; customer <= 3; customer++) {
                for (String type : new String[]{"CURRENT-ACCOUNT", "SAVING-ACCOUNT"}) {
                    BankAccount account = ebankService.save(BankAccount.builder().type(type).customerId(customer)
                            .balance(money(2000 + random.nextInt(6000))).build());
                    Instant date = start;
                    BigDecimal balance = account.getBalance();
                    for (int i = 0; i < 12; i++) {
                        date = date.plus(3 + random.nextInt(4), ChronoUnit.DAYS).plus(random.nextInt(600), ChronoUnit.MINUTES);
                        BigDecimal amount = money(50 + random.nextInt(900));
                        boolean credit = random.nextInt(3) == 0 || balance.compareTo(amount) < 0;
                        balance = operations.importHistory(account.getId(), new NewOperation(credit ? OperationType.CREDIT : OperationType.DEBIT,
                                amount, credit ? "Virement reçu" : "Paiement carte"), date).getBalanceAfter();
                    }
                }
            }
        };
    }

    private static BigDecimal money(int value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.UNNECESSARY);
    }
}
