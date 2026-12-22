package com.ferreteria.ferreteria_backend.controllers;

import com.ferreteria.ferreteria_backend.dto.HistorialVentaDTO;
import com.ferreteria.ferreteria_backend.dto.VentaCompletaDTO;
import com.ferreteria.ferreteria_backend.entities.DetalleVenta;
import com.ferreteria.ferreteria_backend.entities.HistorialVenta;
import com.ferreteria.ferreteria_backend.entities.Producto;
import com.ferreteria.ferreteria_backend.entities.Usuario;
import com.ferreteria.ferreteria_backend.repositories.DetalleVentaRepository;
import com.ferreteria.ferreteria_backend.repositories.HistorialVentaRepository;
import com.ferreteria.ferreteria_backend.repositories.ProductoRepository;
import com.ferreteria.ferreteria_backend.repositories.UsuarioRepository;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/ventas")
public class HistorialVentaController {

    @Autowired private HistorialVentaRepository ventaRepository;
    @Autowired private DetalleVentaRepository detalleRepository;
    @Autowired private ProductoRepository productoRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private InventarioService inventarioService;

    @GetMapping
    public List<HistorialVenta> obtenerTodos() {
        return ventaRepository.findAll();
    }

    // Endpoint legacy endurecido: toma usuario del JWT e inicia total en 0 (se suma al agregar detalles)
    @PostMapping
    @Transactional
    public ResponseEntity<HistorialVenta> crearVenta(@RequestBody(required = false) HistorialVentaDTO dto, Authentication auth) {
        Usuario cajero = obtenerUsuarioAutenticado(auth);

        HistorialVenta venta = new HistorialVenta();
        venta.setUsuario(cajero);
        venta.setTotalVenta(BigDecimal.ZERO);

        return ResponseEntity.status(HttpStatus.CREATED).body(ventaRepository.save(venta));
    }

    // Checkout atómico: todo o nada (cero folios huérfanos), PEPS real y precios de BD
    @PostMapping("/completa")
    @Transactional
    public ResponseEntity<Map<String, Object>> crearVentaCompleta(@RequestBody VentaCompletaDTO dto, Authentication auth) {
        Usuario cajero = obtenerUsuarioAutenticado(auth);

        if (dto == null || dto.items() == null || dto.items().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El carrito no puede estar vacío.");
        }

        // Consolidar repetidos y ordenar por idProducto ascendente para evitar deadlocks
        Map<Integer, BigDecimal> consolidado = new TreeMap<>();
        for (VentaCompletaDTO.VentaItemDTO item : dto.items()) {
            if (item == null || item.idProducto() == null || item.cantidad() == null
                    || item.cantidad().compareTo(BigDecimal.ZERO) <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada artículo requiere producto y cantidad (> 0).");
            }
            consolidado.merge(item.idProducto(), item.cantidad(), BigDecimal::add);
        }

        HistorialVenta venta = new HistorialVenta();
        venta.setUsuario(cajero);
        venta.setTotalVenta(BigDecimal.ZERO);
        venta = ventaRepository.save(venta);

        BigDecimal totalVenta = BigDecimal.ZERO;
        List<DetalleVenta> detallesGuardados = new ArrayList<>();

        for (Map.Entry<Integer, BigDecimal> entry : consolidado.entrySet()) {
            Integer idProducto = entry.getKey();
            BigDecimal cantidad = entry.getValue();

            BigDecimal costoUnitarioPeps = inventarioService.descontarStockPeps(idProducto, cantidad);
            Producto producto = productoRepository.findById(idProducto)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));

            BigDecimal precioUnitario = producto.getPrecioVentaAct();
            if (precioUnitario == null || precioUnitario.compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Precio de venta inválido para: " + producto.getNombre());
            }

            BigDecimal subtotal = precioUnitario.multiply(cantidad).setScale(2, RoundingMode.HALF_UP);

            DetalleVenta detalle = new DetalleVenta();
            detalle.setVenta(venta);
            detalle.setProducto(producto);
            detalle.setCantidad(cantidad);
            detalle.setPrecioUnitario(precioUnitario);
            detalle.setPrecioCompraHistorico(costoUnitarioPeps);
            detalle.setSubtotal(subtotal);

            detallesGuardados.add(detalleRepository.save(detalle));
            totalVenta = totalVenta.add(subtotal);
        }

        venta.setTotalVenta(totalVenta.setScale(2, RoundingMode.HALF_UP));
        venta = ventaRepository.save(venta);

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("idVenta", venta.getIdVenta());
        respuesta.put("fechaVenta", venta.getFechaVenta());
        respuesta.put("totalVenta", venta.getTotalVenta());
        respuesta.put("usuario", venta.getUsuario());
        respuesta.put("detalles", detallesGuardados);

        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    private Usuario obtenerUsuarioAutenticado(Authentication auth) {
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No autenticado.");
        }
        return usuarioRepository.findByNombreUsuario(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario de sesión no encontrado."));
    }
}
