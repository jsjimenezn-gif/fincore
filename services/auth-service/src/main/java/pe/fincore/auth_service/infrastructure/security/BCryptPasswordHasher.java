package pe.fincore.auth_service.infrastructure.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import pe.fincore.auth_service.domain.ports.PasswordHasher;

public class BCryptPasswordHasher implements PasswordHasher {

    private final BCryptPasswordEncoder encoder;

    public BCryptPasswordHasher(int costo) {
        this.encoder = new BCryptPasswordEncoder(costo);
    }

    @Override
    public String hashear(String claro) {
        return encoder.encode(claro);
    }

    @Override
    public boolean coincide(String claro, String hash) {
        return encoder.matches(claro, hash);
    }
}
