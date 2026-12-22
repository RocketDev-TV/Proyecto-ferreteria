package com.ferreteria.ferreteria_backend.controllers;

import com.ferreteria.ferreteria_backend.dto.DetalleVentaDTO;
import com.ferreteria.ferreteria_backend.entities.DetalleVenta;
import com.ferreteria.ferreteria_backend.entities.HistorialVenta;
import com.ferreteria.ferreteria_backend.entities.Producto;
import com.ferreteria.ferreteria_backend.repositories.DetalleVentaRepository;
import com.ferreteria.ferreteria_backend.repositories.HistorialVentaRepository;
import com.ferreteria.ferreteria_backend.repositories.ProductoRepository;
import com.ferreteria.ferreteria_backend.services.InventarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@RestController
@RequestMapping("/api/ventas/detalles")
public class DetalleVentaController {

    @Autowired private DetalleVentaRepository detalleRepository;
    @Autowired private HistorialVentaRepository ventaRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private InventarioService inventarioService;

    @GetMapping
    public List<DetalleVenta> obtenerTodos() {
        return detalleRepository.findAll();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<DetalleVenta> crearDetalle(@RequestBody DetalleVentaDTO dto, Authentication auth) {
        if (dto == null || dto.idVenta() == null || dto.idProducto() == null
                || dto.cantidad() == null || dto.cantidad().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Venta, producto y cantidad (> 0) son obligatorios.");
        }

        HistorialVenta venta = ventaRepository.findById(dto.idVenta())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada."));

        boolean esAdmin = auth != null && auth.getAuthorities().stream()
            .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (auth == null || (!esAdmin && !venta.getUsuario().getNombreUsuario().equals(auth.getName()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes agregar artículos a una venta de otro usuario.");
        }

        BigDecimal costoUnitarioPeps = inventarioService.descontarStockPeps(dto.idProducto(), dto.cantidad());
        Producto producto = productoRepository.findById(dto.idProducto())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));

        BigDecimal precioUnitario = producto.getPrecioVentaAct();
        if (precioUnitario == null || precioUnitario.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Precio de venta inválido para el producto.");
        }

        BigDecimal subtotal = precioUnitario.multiply(dto.cantidad()).setScale(2, RoundingMode.HALF_UP);

        DetalleVenta detalle = new DetalleVenta();
        detalle.setVenta(venta);
        detalle.setProducto(producto);
        detalle.setCantidad(dto.cantidad());
        detalle.setPrecioUnitario(precioUnitario);
        detalle.setPrecioCompraHistorico(costoUnitarioPeps);
        detalle.setSubtotal(subtotal);

        DetalleVenta guardado = detalleRepository.save(detalle);

        BigDecimal totalActual = venta.getTotalVenta() != null ? venta.getTotalVenta() : BigDecimal.ZERO;
        venta.setTotalVenta(totalActual.add(subtotal).setScale(2, RoundingMode.HALF_UP));
        ventaRepository.save(venta);

        return ResponseEntity.status(HttpStatus.CREATED).body(guardado);
    }
}
