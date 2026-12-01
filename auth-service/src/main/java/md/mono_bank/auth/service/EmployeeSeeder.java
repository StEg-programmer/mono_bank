package md.mono_bank.auth.service;

import md.mono_bank.auth.entity.Role;
import md.mono_bank.auth.entity.User;
import md.mono_bank.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * При старте Auth создаёт сотрудника банка, если его ещё нет.
 * Пароль хешируется здесь же, поэтому в SQL-миграции нет готового хеша.
 */
@Component
public class EmployeeSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EmployeeSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String password;

    public EmployeeSeeder(UserRepository users, PasswordEncoder passwordEncoder,
                          @Value("${app.employee.email}") String email,
                          @Value("${app.employee.password}") String password) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.email = email.trim().toLowerCase();
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.existsByEmail(email)) {
            return;
        }
        users.save(new User(UUID.randomUUID(), email, passwordEncoder.encode(password), Role.EMPLOYEE, null));
        log.info("Создан сотрудник банка {}", email);
    }
}
