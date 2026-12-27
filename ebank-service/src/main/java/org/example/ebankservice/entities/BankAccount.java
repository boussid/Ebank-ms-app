package org.example.ebankservice.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.example.ebankservice.model.Customer;

import java.math.BigDecimal;
import java.util.Date;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BankAccount {
    @Id
    private String id;
    private Date createdAt;
    @Column(precision = 15, scale = 2)
    private BigDecimal balance;
    private String type;
    private long customerId;
    @Transient
    private Customer customer;
    // Empêche deux opérations simultanées de calculer un solde à partir de la même valeur
    @Version
    @JsonIgnore
    private Long version;
}
