package com.farmacia.pos.seguridad;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/** Datos del usuario autenticado extraídos del JWT. */
public record UsuarioActual(long id, String username, Rol rol) {

    public static UsuarioActual desdeContexto() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
            throw new IllegalStateException("No hay usuario autenticado");
        }
        return desdeJwt(jwt);
    }

    public static UsuarioActual desdeJwt(Jwt jwt) {
        Number uid = jwt.getClaim("uid");
        return new UsuarioActual(uid.longValue(), jwt.getSubject(), Rol.valueOf(jwt.getClaimAsString("rol")));
    }
}
