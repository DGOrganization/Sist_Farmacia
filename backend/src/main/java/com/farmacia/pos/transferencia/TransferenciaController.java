package com.farmacia.pos.transferencia;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.seguridad.ContextoSucursal;
import com.farmacia.pos.transferencia.TransferenciaDtos.CrearTransferenciaRequest;
import com.farmacia.pos.transferencia.TransferenciaDtos.EnviarRequest;
import com.farmacia.pos.transferencia.TransferenciaDtos.Transferencia;
import com.farmacia.pos.transferencia.TransferenciaDtos.TransferenciaResumen;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/transferencias")
public class TransferenciaController {

    private final TransferenciaService servicio;

    public TransferenciaController(TransferenciaService servicio) {
        this.servicio = servicio;
    }

    /** direccion: ENTRANTES | SALIENTES | (vacío = todas) respecto de la sucursal activa. */
    @GetMapping
    public List<TransferenciaResumen> listar(ContextoSucursal ctx,
                                             @RequestParam(required = false) String direccion,
                                             @RequestParam(required = false) String estado) {
        return servicio.listar(ctx, direccion, estado);
    }

    @GetMapping("/{id}")
    public Transferencia obtener(ContextoSucursal ctx, @PathVariable long id) {
        return servicio.obtener(ctx, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Transferencia crear(ContextoSucursal ctx, @Valid @RequestBody CrearTransferenciaRequest req) {
        return servicio.crear(ctx, req);
    }

    @PostMapping("/{id}/enviar")
    public Transferencia enviar(ContextoSucursal ctx, @PathVariable long id,
                                @Valid @RequestBody(required = false) EnviarRequest req) {
        return servicio.enviar(ctx, id, req);
    }

    @PostMapping("/{id}/recibir")
    public Transferencia recibir(ContextoSucursal ctx, @PathVariable long id) {
        return servicio.recibir(ctx, id);
    }

    @PostMapping("/{id}/cancelar")
    public Transferencia cancelar(ContextoSucursal ctx, @PathVariable long id) {
        return servicio.cancelar(ctx, id);
    }
}
