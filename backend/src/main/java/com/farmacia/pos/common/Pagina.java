package com.farmacia.pos.common;

import java.util.List;

public record Pagina<T>(List<T> contenido, int pagina, int tamano, long total) {
}
