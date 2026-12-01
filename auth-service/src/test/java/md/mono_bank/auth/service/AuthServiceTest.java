package md.mono_bank.auth.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import md.mono_bank.auth.client.CustomerClient;
import md.mono_bank.auth.dto.AuthResponse;
import md.mono_bank.auth.dto.LoginRequest;
import md.mono_bank.auth.dto.RegisterRequest;
import md.mono_bank.auth.entity.Role;
import md.mono_bank.auth.entity.User;
import md.mono_bank.auth.repository.UserRepository;
import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.client.NotificationClient;
import md.mono_bank.common.exception.BusinessException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit-тесты регистрации, входа и JWT. Customer и база — заглушки. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    @Mock
    private UserRepository users;
    @Mock
    private CustomerClient customerClient;
    @Mock
    private NotificationClient notification;
    @Mock
    private AuditClient audit;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private final JwtService jwt = new JwtService(SECRET, 60);
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, encoder, jwt, customerClient, notification, audit);
    }

    private static RegisterRequest register(String email, LocalDate birthDate) {
        return new RegisterRequest(email, "Password123", "Иван", "Иванов", birthDate, "+37360000000");
    }

    @Test
    void registerCreatesCustomerSavesUserAndReturnsToken() {
        UUID customerId = UUID.randomUUID();
        when(users.existsByEmail("ivan@mail.md")).thenReturn(false);
        when(customerClient.create(any(), any(), any(), any(), any(), any()))
                .thenReturn(new CustomerClient.CustomerCreated(customerId));

        AuthResponse response = service.register(register(" Ivan@Mail.MD ", LocalDate.of(2000, 5, 15)));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("ivan@mail.md");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(saved.getValue().getCustomerId()).isEqualTo(customerId);
        // пароль хранится только как хеш BCrypt
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("Password123");
        assertThat(encoder.matches("Password123", saved.getValue().getPasswordHash())).isTrue();

        assertThat(response.token()).isNotBlank();
        assertThat(response.customerId()).isEqualTo(customerId);
        assertThat(response.role()).isEqualTo("CUSTOMER");
        verify(notification).send(eq(customerId), eq("WELCOME"), anyString(), anyString());
    }

    @Test
    void registerWithTakenEmailIs409AndCustomerIsNotCalled() {
        when(users.existsByEmail("ivan@mail.md")).thenReturn(true);

        assertBusiness(() -> service.register(register("ivan@mail.md", LocalDate.of(2000, 5, 15))),
                409, "EMAIL_ALREADY_EXISTS");
        verify(customerClient, never()).create(any(), any(), any(), any(), any(), any());
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void registerUnder18Is422() {
        assertBusiness(() -> service.register(register("young@mail.md", LocalDate.now().minusYears(17))),
                422, "AGE_UNDER_18");
        verify(customerClient, never()).create(any(), any(), any(), any(), any(), any());
    }

    @Test
    void registerWhenCustomerFailsSavesNothing() {
        when(users.existsByEmail(anyString())).thenReturn(false);
        when(customerClient.create(any(), any(), any(), any(), any(), any()))
                .thenThrow(new BusinessException(503, "SERVICE_UNAVAILABLE", "customer-service недоступен"));

        assertBusiness(() -> service.register(register("ivan@mail.md", LocalDate.of(2000, 5, 15))),
                503, "SERVICE_UNAVAILABLE");
        verify(users, never()).saveAndFlush(any());   // «зависшего» пользователя без профиля не будет
    }

    @Test
    void loginWithCorrectPasswordReturnsToken() {
        User user = new User(UUID.randomUUID(), "ivan@mail.md", encoder.encode("Password123"), Role.CUSTOMER, UUID.randomUUID());
        when(users.findByEmail("ivan@mail.md")).thenReturn(Optional.of(user));

        AuthResponse response = service.login(new LoginRequest("IVAN@mail.md", "Password123"));

        assertThat(response.userId()).isEqualTo(user.getId());
        assertThat(response.token()).isNotBlank();
    }

    @Test
    void loginWithWrongPasswordIs401() {
        User user = new User(UUID.randomUUID(), "ivan@mail.md", encoder.encode("Password123"), Role.CUSTOMER, UUID.randomUUID());
        when(users.findByEmail("ivan@mail.md")).thenReturn(Optional.of(user));

        assertBusiness(() -> service.login(new LoginRequest("ivan@mail.md", "wrong-password")), 401, "INVALID_CREDENTIALS");
    }

    @Test
    void loginWithUnknownEmailIsTheSame401() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());

        assertBusiness(() -> service.login(new LoginRequest("nobody@mail.md", "Password123")), 401, "INVALID_CREDENTIALS");
    }

    @Test
    void tokenContainsUserIdCustomerIdAndRole() {
        UUID customerId = UUID.randomUUID();
        User user = new User(UUID.randomUUID(), "ivan@mail.md", "hash", Role.CUSTOMER, customerId);

        Claims claims = parse(jwt.createToken(user));

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.get("customerId", String.class)).isEqualTo(customerId.toString());
        assertThat(claims.get("role", String.class)).isEqualTo("CUSTOMER");
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void employeeTokenHasNoCustomerId() {
        User employee = new User(UUID.randomUUID(), "employee@minibank.md", "hash", Role.EMPLOYEE, null);

        Claims claims = parse(jwt.createToken(employee));

        assertThat(claims.get("role", String.class)).isEqualTo("EMPLOYEE");
        assertThat(claims.get("customerId")).isNull();
    }

    private static Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private static void assertBusiness(ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}
