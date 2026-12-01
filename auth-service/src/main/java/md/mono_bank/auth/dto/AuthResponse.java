package md.mono_bank.auth.dto;

import java.util.UUID;

/** Ответ на регистрацию и вход. token кладётся в заголовок Authorization: Bearer <token>. */
public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UUID userId,
        UUID customerId,
        String role
) {
}
