package org.example.ebankservice.service;

import org.example.ebankservice.entities.BankAccount;
import org.example.ebankservice.feign.CustomerRestClients;
import org.example.ebankservice.repository.BankAccountRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class EbankService {
    public BankAccountRepository accountRepository;
    private CustomerRestClients customerRestClients;

    public EbankService(BankAccountRepository accountRepository, CustomerRestClients customerRestClients) {

        this.accountRepository = accountRepository;
        this.customerRestClients = customerRestClients;
    }

    @McpTool(description = "Get all bank accounts")
    public List<BankAccount> getAllBankAccount() {
        return accountRepository.findAll();
    }

    @McpTool(description = "Get all bank accounts of one customer, using the numeric customer id (1, 2, 3...)")
    public List<BankAccount> getBankAccountsByCustomerId(@McpToolParam(description = "The numeric customer id") Long customerId) {
        return accountRepository.findByCustomerId(customerId);
    }

    @McpTool(description = "Get one bank account by its account id (a UUID, not a customer id), with its customer")
    public BankAccount getBankAccountByID(@McpToolParam(description = "The bank account id (UUID)") String id) {
        BankAccount bankAccount= accountRepository.findById(id)
                .orElseThrow(() -> new AccountNotFoundException(id));
        bankAccount.setCustomer(
                customerRestClients.getCustmerById(bankAccount.getCustomerId()));
        return bankAccount;
    }

    @McpTool(description = "Save a new bank account")
    public BankAccount save(@McpToolParam(description = "The bank account to save (balance, type, customerId)") BankAccount bankAccount) {
        if (bankAccount.getBalance() == null || bankAccount.getBalance().signum() < 0) {
            throw new IllegalArgumentException("Le solde initial doit être positif ou nul");
        }
        bankAccount.setId(UUID.randomUUID().toString());
        bankAccount.setVersion(null);
        bankAccount.setCreatedAt(new Date());
        return accountRepository.save(bankAccount);
    }
}
