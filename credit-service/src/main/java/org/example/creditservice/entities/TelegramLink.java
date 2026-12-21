package org.example.creditservice.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.*;

import java.time.Instant;

/** Un compte Telegram correspond à un seul client, et inversement. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class TelegramLink {
    @Id
    private Long chatId;
    @Column(nullable = false, unique = true)
    private Long customerId;
    @Column(nullable = false)
    private Instant linkedAt;
}
