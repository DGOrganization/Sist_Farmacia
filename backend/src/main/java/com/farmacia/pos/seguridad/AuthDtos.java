package com.farmacia.pos.seguridad;

import java.time.Instant;
import java.util.List;

import com.farmacia.pos.sucursal.Sucursal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank(message = "El usuario es obligatorio") @Size(max = 60) String username,
            @NotBlank(message = "La contraseña es obligatoria") @Size(max = 100) String password) {
    }

    public record PerfilUsuario(long id, String username, String nombreCompleto, Rol rol, List<Sucursal> sucursales) {
    }

    public record LoginResponse(String token, Instant expiraEn, PerfilUsuario usuario) {
    }
}
