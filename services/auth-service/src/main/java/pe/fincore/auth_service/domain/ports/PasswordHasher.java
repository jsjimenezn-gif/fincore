package pe.fincore.auth_service.domain.ports;

public interface PasswordHasher {

    boolean coincide(String claro, String hash);
}
