package com.ferreteria.ferreteria_backend.repositories;

import com.ferreteria.ferreteria_backend.entities.LoteAlmacen;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LoteAlmacenRepository extends JpaRepository<LoteAlmacen, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM LoteAlmacen l WHERE l.producto.idProducto = :idProducto AND l.cantidadDisponible > 0 ORDER BY l.fechaRegistro ASC, l.idLote ASC")
    List<LoteAlmacen> findDisponiblesPepsForUpdate(@Param("idProducto") Integer idProducto);

    Optional<LoteAlmacen> findTopByProducto_IdProductoOrderByFechaRegistroDescIdLoteDesc(Integer idProducto);
}
