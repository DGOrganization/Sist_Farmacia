package com.farmacia.pos.auditoria;

import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Bitácora de auditoría. Se escribe dentro de la transacción del caso de uso,
 * de modo que si la operación se revierte, su registro de auditoría también.
 */
@Service
public class AuditoriaService {

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public AuditoriaService(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public void registrar(Long usuarioId, String username, Long sucursalId, String accion,
                          String entidad, Long entidadId, Map<String, ?> detalle) {
        jdbc.sql("""
                INSERT INTO auditoria (usuario_id, username, sucursal_id, accion, entidad, entidad_id, detalle, ip)
                VALUES (:uid, :username, :sid, :accion, :entidad, :eid, CAST(:detalle AS jsonb), :ip)""")
                .param("uid", usuarioId)
                .param("username", username)
                .param("sid", sucursalId)
                .param("accion", accion)
                .param("entidad", entidad)
                .param("eid", entidadId)
                .param("detalle", json(detalle))
                .param("ip", ipActual())
                .update();
    }

    private String json(Map<String, ?> detalle) {
        if (detalle == null || detalle.isEmpty()) {
            return null;
        }
        try {
            return mapper.writeValueAsString(detalle);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private static String ipActual() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest().getRemoteAddr();
        }
        return null;
    }
}
