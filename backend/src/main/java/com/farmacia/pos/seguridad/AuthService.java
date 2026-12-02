package com.farmacia.pos.seguridad;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.config.AppProperties;
import com.farmacia.pos.seguridad.AuthDtos.LoginResponse;
import com.farmacia.pos.seguridad.AuthDtos.PerfilUsuario;

@Service
public class AuthService {

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final AccesoSucursalService acceso;
    private final AuditoriaService auditoria;
    private final AppProperties props;
    /** Hash BCrypt real usado para igualar el tiempo de respuesta cuando el usuario no existe. */
    private final String hashFicticio;

    public AuthService(JdbcClient jdbc, PasswordEncoder encoder, JwtEncoder jwtEncoder,
                       AccesoSucursalService acceso, AuditoriaService auditoria, AppProperties props) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.jwtEncoder = jwtEncoder;
        this.acceso = acceso;
        this.auditoria = auditoria;
        this.props = props;
        this.hashFicticio = encoder.encode("usuario-inexistente");
    }

    private record FilaUsuario(long id, String username, String nombreCompleto, String passwordHash,
                               String rol, boolean activo) {
    }

    @Transactional
    public LoginResponse login(String username, String password) {
        Optional<FilaUsuario> fila = jdbc.sql("""
                SELECT u.id, u.username, u.nombre_completo, u.password_hash, r.codigo AS rol, u.activo
                FROM usuarios u JOIN roles r ON r.id = u.rol_id
                WHERE lower(u.username) = lower(:username)""")
                .param("username", username.trim())
                .query(FilaUsuario.class).optional();

        boolean ok = encoder.matches(password, fila.map(FilaUsuario::passwordHash).orElse(hashFicticio));
        if (fila.isEmpty() || !ok || !fila.get().activo()) {
            auditoria.registrar(fila.map(FilaUsuario::id).orElse(null), username, null,
                    "LOGIN_FALLIDO", "usuario", null, null);
            throw new BadCredentialsException("credenciales");
        }

        FilaUsuario u = fila.get();
        Rol rol = Rol.valueOf(u.rol());
        var sucursales = acceso.sucursalesPermitidas(u.id(), rol);
        if (sucursales.isEmpty()) {
            throw NegocioException.prohibido("El usuario no tiene sucursales asignadas.");
        }

        Instant ahora = Instant.now();
        Instant expira = ahora.plus(props.seguridad().jwtExpiracionMinutos(), ChronoUnit.MINUTES);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("farmacia-pos")
                .subject(u.username())
                .issuedAt(ahora)
                .expiresAt(expira)
                .claim("uid", u.id())
                .claim("rol", rol.name())
                .claim("nombre", u.nombreCompleto())
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        jdbc.sql("UPDATE usuarios SET ultimo_acceso = now() WHERE id = :id").param("id", u.id()).update();
        auditoria.registrar(u.id(), u.username(), null, "LOGIN", "usuario", u.id(), Map.of("rol", rol.name()));

        return new LoginResponse(token, expira,
                new PerfilUsuario(u.id(), u.username(), u.nombreCompleto(), rol, sucursales));
    }

    public PerfilUsuario perfil(UsuarioActual actual) {
        String nombre = jdbc.sql("SELECT nombre_completo FROM usuarios WHERE id = :id AND activo")
                .param("id", actual.id()).query(String.class).optional()
                .orElseThrow(() -> NegocioException.prohibido("Usuario inactivo."));
        return new PerfilUsuario(actual.id(), actual.username(), nombre, actual.rol(),
                acceso.sucursalesPermitidas(actual.id(), actual.rol()));
    }
}
