package com.ferreteria.ferreteria_backend.services;

import com.ferreteria.ferreteria_backend.entities.LoteAlmacen;
import com.ferreteria.ferreteria_backend.entities.Producto;
import com.ferreteria.ferreteria_backend.repositories.LoteAlmacenRepository;
import com.ferreteria.ferreteria_backend.repositories.ProductoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class InventarioService {

    private static final Logger log = LoggerFactory.getLogger(InventarioService.class);

    @Autowired
    private ProductoRepository productoRepository;

    @Autowired
    private LoteAlmacenRepository loteAlmacenRepository;

    @Transactional
    public void descontarStock(Integer idProducto, BigDecimal cantidadVendida) {
        descontarStockPeps(idProducto, cantidadVendida);
    }

    @Transactional
    public BigDecimal descontarStockPeps(Integer idProducto, BigDecimal cantidadVendida) {
        if (idProducto == null || cantidadVendida == null || cantidadVendida.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Producto y cantidad (> 0) son obligatorios.");
        }

        Producto producto = productoRepository.findByIdForUpdate(idProducto)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));

        BigDecimal stockActual = producto.getStockTotal() != null ? producto.getStockTotal() : BigDecimal.ZERO;
        if (stockActual.compareTo(cantidadVendida) < 0) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Stock insuficiente para " + producto.getNombre() + " (disponible: " + stockActual + ")."
            );
        }

        List<LoteAlmacen> lotes = loteAlmacenRepository.findDisponiblesPepsForUpdate(idProducto);
        BigDecimal pendiente = cantidadVendida;
        BigDecimal costoTotal = BigDecimal.ZERO;

        for (LoteAlmacen lote : lotes) {
            if (pendiente.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal disponible = lote.getCantidadDisponible() != null ? lote.getCantidadDisponible() : BigDecimal.ZERO;
            if (disponible.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal tomado = disponible.compareTo(pendiente) <= 0 ? disponible : pendiente;
            lote.setCantidadDisponible(disponible.subtract(tomado));
            loteAlmacenRepository.save(lote);

            BigDecimal precioLote = lote.getPrecioCompra() != null ? lote.getPrecioCompra() : BigDecimal.ZERO;
            costoTotal = costoTotal.add(tomado.multiply(precioLote));
            pendiente = pendiente.subtract(tomado);
        }

        // Respaldo solo si stock legacy no tenía lotes suficientes registrados
        if (pendiente.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal costoRespaldo = loteAlmacenRepository
                .findTopByProducto_IdProductoOrderByFechaRegistroDescIdLoteDesc(idProducto)
                .map(LoteAlmacen::getPrecioCompra)
                .orElseGet(() -> {
                    BigDecimal precioVenta = producto.getPrecioVentaAct() != null ? producto.getPrecioVentaAct() : BigDecimal.ZERO;
                    return precioVenta.multiply(new BigDecimal("0.70")).setScale(2, RoundingMode.HALF_UP);
                });
            log.warn("Producto {} sin lotes suficientes para cubrir {} unidad(es); usando costo respaldo {}", idProducto, pendiente, costoRespaldo);
            costoTotal = costoTotal.add(pendiente.multiply(costoRespaldo));
        }

        producto.setStockTotal(stockActual.subtract(cantidadVendida));
        productoRepository.save(producto);

        return costoTotal.divide(cantidadVendida, 2, RoundingMode.HALF_UP);
    }

    @Transactional
    public void agregarStock(Integer idProducto, BigDecimal cantidadEntrante) {
        if (idProducto == null || cantidadEntrante == null || cantidadEntrante.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Producto y cantidad entrante (> 0) son obligatorios.");
        }

        Producto producto = productoRepository.findByIdForUpdate(idProducto)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Producto no encontrado."));

        BigDecimal stockActual = producto.getStockTotal() != null ? producto.getStockTotal() : BigDecimal.ZERO;
        producto.setStockTotal(stockActual.add(cantidadEntrante));
        productoRepository.save(producto);
    }
}
