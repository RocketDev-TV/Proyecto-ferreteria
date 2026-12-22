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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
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
    public ResponseEntity<DetalleVenta> crearDetalle(@RequestBody DetalleVentaDTO dto) {
        if (dto == null || dto.idVenta() == null || dto.idProducto() == null || !esPositivo(dto.cantidad())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Venta, producto y cantidad (> 0) son obligatorios.");
        }

        HistorialVenta venta = ventaRepository.findById(dto.idVenta())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venta no encontrada."));
        Producto producto = productoRepository.findById(dto.idProducto())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));

        inventarioService.descontarStock(dto.idProducto(), dto.cantidad());

        DetalleVenta detalle = new DetalleVenta();
        detalle.setVenta(venta);
        detalle.setProducto(producto);
        detalle.setCantidad(dto.cantidad());
        detalle.setPrecioUnitario(dto.precioUnitario());
        detalle.setPrecioCompraHistorico(dto.precioCompraHistorico());
        detalle.setSubtotal(dto.subtotal());

        return ResponseEntity.status(HttpStatus.CREATED).body(detalleRepository.save(detalle));
    }

    private boolean esPositivo(Number valor) {
        return valor != null && new BigDecimal(valor.toString()).compareTo(BigDecimal.ZERO) > 0;
    }
}