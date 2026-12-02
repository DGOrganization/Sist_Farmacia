package com.farmacia.pos.seguridad;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.seguridad.AuthDtos.LoginRequest;
import com.farmacia.pos.seguridad.AuthDtos.LoginResponse;
import com.farmacia.pos.seguridad.AuthDtos.PerfilUsuario;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return auth.login(req.username(), req.password());
    }

    @GetMapping("/me")
    public PerfilUsuario me() {
        return auth.perfil(UsuarioActual.desdeContexto());
    }
}
