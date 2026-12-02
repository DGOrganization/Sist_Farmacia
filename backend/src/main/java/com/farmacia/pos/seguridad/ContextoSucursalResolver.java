package com.farmacia.pos.seguridad;

import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.farmacia.pos.common.NegocioException;

/**
 * Resuelve parámetros {@link ContextoSucursal} leyendo la cabecera X-Sucursal-Id
 * y validando en BD que el usuario autenticado pueda operar esa sucursal.
 */
@Component
public class ContextoSucursalResolver implements HandlerMethodArgumentResolver {

    public static final String CABECERA = "X-Sucursal-Id";

    private final AccesoSucursalService acceso;

    public ContextoSucursalResolver(AccesoSucursalService acceso) {
        this.acceso = acceso;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return ContextoSucursal.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav,
                                  NativeWebRequest request, WebDataBinderFactory binderFactory) {
        String valor = request.getHeader(CABECERA);
        if (valor == null || valor.isBlank()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "SUCURSAL_REQUERIDA",
                    "Debe indicar la sucursal activa (cabecera " + CABECERA + ").");
        }
        long sucursalId;
        try {
            sucursalId = Long.parseLong(valor.trim());
        } catch (NumberFormatException e) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "SUCURSAL_INVALIDA", "Sucursal inválida.");
        }
        return acceso.validar(UsuarioActual.desdeContexto(), sucursalId);
    }
}
