package com.artisan.crust.service;

import com.artisan.crust.dto.AuthResponse;
import com.artisan.crust.dto.LoginRequest;
import com.artisan.crust.dto.RegisterRequest;
import com.artisan.crust.dto.UserResponse;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.exception.EmailAlreadyRegisteredException;
import com.artisan.crust.exception.InvalidCredentialsException;
import com.artisan.crust.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    /** Valid hash compared against when the email is unknown, to equalize login timing. */
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing-equalization");
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = normalize(req.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException(email);
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName());
        user.setRole(Role.CUSTOMER);
        return toAuthResponse(users.save(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmail(normalize(req.email())).orElse(null);
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean passwordOk = passwordEncoder.matches(req.password(), hash);
        if (user == null || !passwordOk || !user.isEnabled()) {
            throw new InvalidCredentialsException();
        }
        return toAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(Jwt jwt) {
        Long id = Long.valueOf(jwt.getSubject());
        return users.findById(id)
                .map(UserResponse::from)
                .orElseThrow(InvalidCredentialsException::new);
    }

    /** Emails are stored and matched lowercase (citext was dropped in Phase 1). */
    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthResponse toAuthResponse(User user) {
        return new AuthResponse(tokenService.issue(user), tokenService.expirySeconds(),
                UserResponse.from(user));
    }
}
