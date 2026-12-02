package com.farmacia.pos.caja;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import java.util.List;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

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

    public record MovimientoRequest(
            @NotNull @Pattern(regexp = "INGRESO|EGRESO") String tipo,
            @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal monto,
            @NotBlank @Size(max = 250) String motivo) {
    }

    public record Movimiento(long id, String tipo, BigDecimal monto, String motivo, String usuario,
                             OffsetDateTime creadoEn) {
    }

    public record CerrarTurnoRequest(
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal efectivoDeclarado,
            @Size(max = 500) String observaciones) {
    }

    /** Corte de caja: X (parcial, turno abierto) o Z (turno cerrado). */
    public record ResumenTurno(Turno turno, int ventas, int ventasAnuladas, BigDecimal totalVendido,
                               BigDecimal totalAnulado, BigDecimal ventasEfectivo, BigDecimal ventasTarjeta,
                               BigDecimal ventasTransferencia, BigDecimal ingresos, BigDecimal egresos,
                               BigDecimal efectivoEsperado, List<Movimiento> movimientos) {
    }
}
