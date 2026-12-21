package org.example.creditservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.*;

import java.time.Instant;

/** Code à usage unique, créé depuis une session Angular authentifiée. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class TelegramLinkCode {
    @Id
    private Long customerId;
    @Column(nullable = false, unique = true)
    private String code;
    @Column(nullable = false)
    private Instant expiresAt;
}
