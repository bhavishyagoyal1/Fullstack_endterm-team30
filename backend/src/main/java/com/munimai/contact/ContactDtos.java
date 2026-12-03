package com.munimai.contact;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class ContactDtos {

    private ContactDtos() {
    }

    public record ContactView(
            Long id,
            String name,
            String phoneNumber,
            String notes,
            BigDecimal balance,
            String balanceMeaning,
            Instant lastEntryAt,
            boolean archived,
            Instant createdAt
    ) {
    }

    public record ContactRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 40) String phoneNumber,
            @Size(max = 500) String notes
    ) {
    }
}
