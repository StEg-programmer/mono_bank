package md.mono_bank.auth.dto;

import md.mono_bank.auth.entity.User;

import java.util.UUID;

/** Кто я. Хеш пароля наружу не отдаём. */
public record UserResponse(UUID userId, String email, String role, UUID customerId) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getEmail(), u.getRole().name(), u.getCustomerId());
    }
}
