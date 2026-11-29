package pe.fincore.auth_service.infrastructure.controllers;

public record LoginResponse(String accessToken, String tokenType, String expiresAt) {
}
