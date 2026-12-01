package md.mono_bank.auth.service;

import md.mono_bank.auth.client.CustomerClient;
import md.mono_bank.auth.dto.AuthResponse;
import md.mono_bank.auth.dto.LoginRequest;
import md.mono_bank.auth.dto.RegisterRequest;
import md.mono_bank.auth.dto.UserResponse;
import md.mono_bank.auth.entity.Role;
import md.mono_bank.auth.entity.User;
import md.mono_bank.auth.repository.UserRepository;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.client.NotificationClient;
import md.mono_bank.common.exception.BusinessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwt;
    private final CustomerClient customerClient;
    private final NotificationClient notification;
    private final AuditClient audit;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService jwt,
                       CustomerClient customerClient, NotificationClient notification, AuditClient audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
        this.customerClient = customerClient;
        this.notification = notification;
        this.audit = audit;
    }

    /**
     * Регистрация (ТЗ, раздел 8.2):
     * 1) проверки → 2) Customer создаёт профиль → 3) только потом сохраняем пользователя → 4) токен.
     * Если Customer не ответил, мы ничего не сохранили и пользователь просто повторит регистрацию.
     */
    public AuthResponse register(RegisterRequest req) {
        String email = normalize(req.email());

        if (req.birthDate().plusYears(18).isAfter(LocalDate.now())) {
            throw BusinessException.unprocessable("AGE_UNDER_18", "Регистрация доступна с 18 лет");
        }
        if (users.existsByEmail(email)) {
            throw BusinessException.conflict("EMAIL_ALREADY_EXISTS", "Пользователь с таким email уже есть");
        }

        UUID userId = UUID.randomUUID();
        // Сетевой вызов — ДО записи в свою базу. Ошибки Customer (4xx) пробрасываются как есть, сбой → 503
        CustomerClient.CustomerCreated customer = customerClient.create(userId, req.firstName(), req.lastName(),
                email, req.phone(), req.birthDate());

        User user = new User(userId, email, passwordEncoder.encode(req.password()), Role.CUSTOMER, customer.id());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Два одновременных запроса с одним email: второй упрётся в UNIQUE
            throw BusinessException.conflict("EMAIL_ALREADY_EXISTS", "Пользователь с таким email уже есть");
        }

        notification.send(customer.id(), "WELCOME", "Добро пожаловать в MiniBank",
                "Здравствуйте, " + req.firstName() + "! Ваш аккаунт создан.");
        audit.log("USER_REGISTERED", userId, customer.id(), userId);

        return toResponse(user);
    }

    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmail(normalize(req.email()))
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                // Одинаковая ошибка для «нет такого email» и «неверный пароль» — не подсказываем взломщику
                .orElseThrow(() -> new BusinessException(401, "INVALID_CREDENTIALS", "Неверный email или пароль"));

        audit.log("LOGIN_SUCCEEDED", user.getId(), user.getCustomerId(), user.getId());
        return toResponse(user);
    }

    public UserResponse me(UUID userId) {
        return users.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> BusinessException.notFound("USER_NOT_FOUND", "Пользователь не найден"));
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(jwt.createToken(user), "Bearer", jwt.ttlSeconds(),
                user.getId(), user.getCustomerId(), user.getRole().name());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase();
    }
}
