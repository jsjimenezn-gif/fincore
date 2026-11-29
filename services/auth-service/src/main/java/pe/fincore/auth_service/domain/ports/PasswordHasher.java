package pe.fincore.auth_service.domain.ports;

public interface PasswordHasher {

    String hashear(String claro);

    boolean coincide(String claro, String hash);
}
