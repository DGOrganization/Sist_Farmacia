package com.farmacia.pos.transferencia;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class TransferenciaDtos {

    private TransferenciaDtos() {
    }

    public record ItemTransferencia(@NotNull Long productoId, @NotNull @Min(1) @Max(99999) Integer cantidad) {
    }

    /** La sucursal activa debe ser el origen o el destino. */
    public record CrearTransferenciaRequest(
            @NotNull Long sucursalOrigenId,
            @NotNull Long sucursalDestinoId,
            @NotEmpty @Size(max = 100) List<@Valid ItemTransferencia> items,
            @Size(max = 500) String observaciones) {
    }

    /** Cantidades a enviar (opcional: por defecto, lo solicitado). Cantidad 0 = no se envía. */
    public record EnviarRequest(List<@Valid ItemEnvio> items) {
    }

    public record ItemEnvio(@NotNull Long productoId, @NotNull @Min(0) @Max(99999) Integer cantidad) {
    }

    public record LoteTransferido(String numeroLote, LocalDate fechaVencimiento, int cantidad) {
    }

    public record LineaTransferencia(long productoId, String sku, String nombreComercial, String presentacion,
                                     int cantidadSolicitada, Integer cantidadEnviada, int stockOrigen,
                                     List<LoteTransferido> lotes) {
    }

    public record Transferencia(long id, String numero, String estado, long sucursalOrigenId, String origen,
                                long sucursalDestinoId, String destino, String observaciones, String solicitadoPor,
                                OffsetDateTime solicitadoEn, String enviadoPor, OffsetDateTime enviadoEn,
                                String recibidoPor, OffsetDateTime recibidoEn, String canceladoPor,
                                OffsetDateTime canceladoEn, List<LineaTransferencia> lineas) {
    }

    public record TransferenciaResumen(long id, String numero, String estado, long sucursalOrigenId, String origen,
                                       long sucursalDestinoId, String destino, int productos, int unidades,
                                       String solicitadoPor, OffsetDateTime solicitadoEn,
                                       OffsetDateTime actualizadoEn) {
    }
}
