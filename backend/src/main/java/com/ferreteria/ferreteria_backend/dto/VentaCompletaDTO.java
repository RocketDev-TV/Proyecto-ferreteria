package com.ferreteria.ferreteria_backend.dto;

import java.math.BigDecimal;
import java.util.List;

public record VentaCompletaDTO(
    List<VentaItemDTO> items
) {
    public record VentaItemDTO(
        Integer idProducto,
        BigDecimal cantidad
    ) {}
}
