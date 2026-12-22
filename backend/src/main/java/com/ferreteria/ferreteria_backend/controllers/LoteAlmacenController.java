package com.ferreteria.ferreteria_backend.controllers;

import com.ferreteria.ferreteria_backend.dto.LoteAlmacenDTO;
import com.ferreteria.ferreteria_backend.entities.LoteAlmacen;
import com.ferreteria.ferreteria_backend.entities.Producto;
import com.ferreteria.ferreteria_backend.entities.Proveedor;
import com.ferreteria.ferreteria_backend.repositories.LoteAlmacenRepository;
import com.ferreteria.ferreteria_backend.repositories.ProductoRepository;
import com.ferreteria.ferreteria_backend.repositories.ProveedorRepository;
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
@RequestMapping("/api/lotes")
public class LoteAlmacenController {

    @Autowired private LoteAlmacenRepository loteRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private ProveedorRepository proveedorRepository;
    @Autowired private InventarioService inventarioService;

    @GetMapping
    public List<LoteAlmacen> obtenerTodos() {
        return loteRepository.findAll();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<LoteAlmacen> crearLote(@RequestBody LoteAlmacenDTO dto) {
        if (dto == null || dto.idProducto() == null || dto.idProveedor() == null
                || !esPositivo(dto.cantidadInicial()) || esNegativo(dto.precioCompra())) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Producto, proveedor, cantidad inicial (> 0) y precio de compra (>= 0) válidos son obligatorios."
            );
        }

        Producto prod = productoRepository.findById(dto.idProducto())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));
        Proveedor prov = proveedorRepository.findById(dto.idProveedor())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proveedor no encontrado."));

        inventarioService.agregarStock(dto.idProducto(), dto.cantidadInicial());

        LoteAlmacen lote = new LoteAlmacen();
        lote.setProducto(prod);
        lote.setProveedor(prov);
        lote.setCantidadInicial(dto.cantidadInicial());
        lote.setCantidadDisponible(dto.cantidadInicial());
        lote.setPrecioCompra(dto.precioCompra());

        return ResponseEntity.status(HttpStatus.CREATED).body(loteRepository.save(lote));
    }

    private boolean esPositivo(Number valor) {
        return valor != null && new BigDecimal(valor.toString()).compareTo(BigDecimal.ZERO) > 0;
    }

    private boolean esNegativo(Number valor) {
        return valor == null || new BigDecimal(valor.toString()).compareTo(BigDecimal.ZERO) < 0;
    }
}