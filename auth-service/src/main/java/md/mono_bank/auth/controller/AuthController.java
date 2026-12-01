package md.mono_bank.auth.controller;

import jakarta.validation.Valid;
import md.mono_bank.auth.dto.AuthResponse;
import md.mono_bank.auth.dto.LoginRequest;
import md.mono_bank.auth.dto.RegisterRequest;
import md.mono_bank.auth.dto.UserResponse;
import md.mono_bank.auth.service.AuthService;
import md.mono_bank.common.http.Headers;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    /** Открыт для всех (Gateway пропускает без токена). */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return service.register(request);
    }

    /** Открыт для всех. */
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return service.login(request);
    }

    /** Кто я — по заголовку X-User-Id, который поставил Gateway. */
    @GetMapping("/me")
    public UserResponse me(@RequestHeader(Headers.USER_ID) UUID userId) {
        return service.me(userId);
    }
}
