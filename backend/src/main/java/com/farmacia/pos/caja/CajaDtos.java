package com.farmacia.pos.caja;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public final class CajaDtos {

    private CajaDtos() {
    }

    public record CajaEstado(long id, String nombre, Long turnoId, String cajero) {
    }

    public record Turno(long id, long cajaId, String caja, long sucursalId, long usuarioId, String cajero,
                        String estado, BigDecimal montoApertura, OffsetDateTime abiertoEn, OffsetDateTime cerradoEn,
                        BigDecimal efectivoEsperado, BigDecimal efectivoDeclarado, BigDecimal diferencia,
                        String observaciones) {
    }

    public record AbrirTurnoRequest(
            @NotNull Long cajaId,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal montoApertura) {
    }
}
