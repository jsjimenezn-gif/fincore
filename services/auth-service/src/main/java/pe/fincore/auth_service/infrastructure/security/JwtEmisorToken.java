package pe.fincore.auth_service.infrastructure.security;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import pe.fincore.auth_service.domain.model.Rol;
import pe.fincore.auth_service.domain.model.TokenAcceso;
import pe.fincore.auth_service.domain.model.Usuario;
import pe.fincore.auth_service.domain.ports.EmisorToken;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class JwtEmisorToken implements EmisorToken {

    private final JwtEncoder encoder;
    private final String keyId;
    private final String emisor;
    private final Duration vigencia;

    public JwtEmisorToken(JwtEncoder encoder, String keyId, String emisor, Duration vigencia) {
        this.encoder = encoder;
        this.keyId = keyId;
        this.emisor = emisor;
        this.vigencia = vigencia;
    }

    @Override
    public TokenAcceso emitir(Usuario usuario, Instant ahora) {
        Instant expiraEn = ahora.plus(vigencia);
        List<String> roles = usuario.roles().stream().map(Rol::name).sorted().toList();

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(usuario.id().toString())
                .issuedAt(ahora)
                .expiresAt(expiraEn)
                .id(UUID.randomUUID().toString())
                .claim("username", usuario.username())
                .claim("roles", roles);
        if (usuario.customerId() != null) {
            claims.claim("customer_id", usuario.customerId().toString());
        }

        JwsHeader cabecera = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keyId).build();
        String valor = encoder.encode(JwtEncoderParameters.from(cabecera, claims.build())).getTokenValue();
        return new TokenAcceso(valor, expiraEn);
    }
}
