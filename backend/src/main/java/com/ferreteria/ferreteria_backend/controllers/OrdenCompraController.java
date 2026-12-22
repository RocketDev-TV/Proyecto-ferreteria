package com.ferreteria.ferreteria_backend.controllers;

import com.ferreteria.ferreteria_backend.dtos.*;
import com.ferreteria.ferreteria_backend.entities.*;
import com.ferreteria.ferreteria_backend.repositories.*;
import com.ferreteria.ferreteria_backend.services.InventarioService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ordenes")
public class OrdenCompraController {

    @Autowired private OrdenCompraRepository ordenRepo;
    @Autowired private LoteAlmacenRepository loteRepo;
    @Autowired private ProductoRepository productoRepo;
    @Autowired private ProveedorRepository proveedorRepo;
    @Autowired private InventarioService inventarioService;

    @GetMapping("/pendientes")
    public List<OrdenCompra> obtenerPendientes() {
        return ordenRepo.findByEstado("ENVIADA");
    }

    @PostMapping("/{id}/recibir")
    @Transactional
    public ResponseEntity<Map<String, String>> recibirOrden(@PathVariable Integer id) {
        OrdenCompra orden = ordenRepo.findByIdForUpdate(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Orden de compra no encontrada."));

        if (!"ENVIADA".equals(orden.getEstado())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La orden no está en tránsito o ya fue recibida.");
        }

        if (orden.getDetalles() == null || orden.getDetalles().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La orden no contiene artículos para recibir.");
        }

        orden.setEstado("COMPLETADA");
        orden.setFechaRecepcion(LocalDateTime.now());

        for (DetalleOrdenCompra detalle : orden.getDetalles()) {
            BigDecimal cantidad = detalle.getCantidadSolicitada();
            BigDecimal precio = detalle.getPrecioUnitarioEsperado();
            if (cantidad == null || cantidad.compareTo(BigDecimal.ZERO) <= 0
                    || precio == null || precio.compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cantidad o precio inválido en un renglón de la orden.");
            }

            detalle.setCantidadRecibida(cantidad);

            LoteAlmacen nuevoLote = new LoteAlmacen();
            nuevoLote.setProducto(detalle.getProducto());
            nuevoLote.setProveedor(orden.getProveedor());
            nuevoLote.setCantidadInicial(cantidad);
            nuevoLote.setCantidadDisponible(cantidad);
            nuevoLote.setPrecioCompra(precio);
            loteRepo.save(nuevoLote);

            inventarioService.agregarStock(detalle.getProducto().getIdProducto(), cantidad);
        }

        ordenRepo.save(orden);
        return ResponseEntity.ok(Map.of("mensaje", "Orden recibida e inventario actualizado con éxito."));
    }

    @PostMapping("/crear")
    @Transactional
    public ResponseEntity<Map<String, Object>> crearOrdenNueva(@RequestBody OrdenNuevaDTO request) {
        if (request == null || request.getIdProveedor() == null
                || request.getDetalles() == null || request.getDetalles().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proveedor y al menos un artículo son obligatorios.");
        }

        Proveedor prov = proveedorRepo.findById(request.getIdProveedor())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proveedor no encontrado."));

        OrdenCompra nuevaOrden = new OrdenCompra();
        nuevaOrden.setProveedor(prov);
        nuevaOrden.setEstado("ENVIADA");

        List<DetalleOrdenCompra> listaDetalles = new ArrayList<>();
        BigDecimal granTotal = BigDecimal.ZERO;

        for (DetalleNuevoDTO dto : request.getDetalles()) {
            if (dto == null || dto.getIdProducto() == null
                    || dto.getCantidad() == null || dto.getCantidad().compareTo(BigDecimal.ZERO) <= 0
                    || dto.getPrecioUnitario() == null || dto.getPrecioUnitario().compareTo(BigDecimal.ZERO) < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cada renglón requiere producto, cantidad (> 0) y precio (>= 0).");
            }

            Producto prod = productoRepo.findById(dto.getIdProducto())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));

            DetalleOrdenCompra det = new DetalleOrdenCompra();
            det.setOrdenCompra(nuevaOrden);
            det.setProducto(prod);
            det.setCantidadSolicitada(dto.getCantidad());
            det.setPrecioUnitarioEsperado(dto.getPrecioUnitario());

            BigDecimal subtotal = dto.getCantidad().multiply(dto.getPrecioUnitario()).setScale(2, RoundingMode.HALF_UP);
            det.setSubtotal(subtotal);
            granTotal = granTotal.add(subtotal);

            listaDetalles.add(det);
        }

        nuevaOrden.setDetalles(listaDetalles);
        nuevaOrden.setTotalEstimado(granTotal.setScale(2, RoundingMode.HALF_UP));
        OrdenCompra guardada = ordenRepo.save(nuevaOrden);

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("mensaje", "Orden generada exitosamente.");
        respuesta.put("idOrden", guardada.getIdOrden());
        respuesta.put("totalEstimado", guardada.getTotalEstimado());

        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }
}
