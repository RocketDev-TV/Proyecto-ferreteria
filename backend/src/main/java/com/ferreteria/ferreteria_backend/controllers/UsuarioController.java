package com.ferreteria.ferreteria_backend.controllers;

import com.ferreteria.ferreteria_backend.dto.UsuarioDTO;
import com.ferreteria.ferreteria_backend.entities.Rol;
import com.ferreteria.ferreteria_backend.entities.Usuario;
import com.ferreteria.ferreteria_backend.repositories.RolRepository;
import com.ferreteria.ferreteria_backend.repositories.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @GetMapping
    public List<Usuario> obtenerTodos() {
        return usuarioRepository.findAll();
    }

    @PostMapping
    public ResponseEntity<Usuario> crearUsuario(@RequestBody UsuarioDTO dto) {
        if (dto == null
                || dto.nombreCompleto() == null || dto.nombreCompleto().isBlank()
                || dto.nombreUsuario() == null || dto.nombreUsuario().isBlank()
                || dto.contrasena() == null || dto.contrasena().length() < 6
                || dto.idRol() == null) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Todos los campos son obligatorios y la contraseña debe tener al menos 6 caracteres."
            );
        }

        String username = dto.nombreUsuario().trim();
        if (usuarioRepository.findByNombreUsuario(username).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El nombre de usuario ya existe.");
        }

        Rol rolAsignado = rolRepository.findById(dto.idRol())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El rol especificado no existe."));

        Usuario nuevoUsuario = new Usuario();
        nuevoUsuario.setRol(rolAsignado);
        nuevoUsuario.setNombreCompleto(dto.nombreCompleto().trim());
        nuevoUsuario.setNombreUsuario(username);
        nuevoUsuario.setContrasena(passwordEncoder.encode(dto.contrasena()));

        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioRepository.save(nuevoUsuario));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Usuario> actualizarUsuario(@PathVariable Integer id, @RequestBody UsuarioDTO dto) {
        if (dto == null
                || dto.nombreCompleto() == null || dto.nombreCompleto().isBlank()
                || dto.nombreUsuario() == null || dto.nombreUsuario().isBlank()
                || dto.idRol() == null) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Nombre completo, usuario y rol son obligatorios."
            );
        }

        Usuario usuarioExistente = usuarioRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));

        String username = dto.nombreUsuario().trim();
        usuarioRepository.findByNombreUsuario(username)
            .filter(otro -> !otro.getIdUsuario().equals(id))
            .ifPresent(otro -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El nombre de usuario ya está en uso.");
            });

        Rol rolAsignado = rolRepository.findById(dto.idRol())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El rol especificado no existe."));

        if (Integer.valueOf(1).equals(id) && !"ADMIN".equalsIgnoreCase(rolAsignado.getTipoRol())) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "No se puede quitar el rol ADMIN al administrador principal."
            );
        }

        usuarioExistente.setNombreCompleto(dto.nombreCompleto().trim());
        usuarioExistente.setNombreUsuario(username);
        usuarioExistente.setRol(rolAsignado);

        if (dto.contrasena() != null && !dto.contrasena().isBlank()) {
            if (dto.contrasena().length() < 6) {
                throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "La nueva contraseña debe tener al menos 6 caracteres."
                );
            }
            usuarioExistente.setContrasena(passwordEncoder.encode(dto.contrasena()));
        }

        return ResponseEntity.ok(usuarioRepository.save(usuarioExistente));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminarUsuario(@PathVariable Integer id, Authentication authentication) {
        if (Integer.valueOf(1).equals(id)) {
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "No se puede eliminar al administrador principal."
            );
        }

        Usuario usuario = usuarioRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado."));

        if (authentication != null && usuario.getNombreUsuario().equals(authentication.getName())) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "No puedes eliminar tu propio usuario en sesión."
            );
        }

        usuarioRepository.delete(usuario);
        return ResponseEntity.noContent().build();
    }
}