package com.ferreteria.ferreteria_backend.controllers;

import com.ferreteria.ferreteria_backend.dto.AuthDTO;
import com.ferreteria.ferreteria_backend.repositories.UsuarioRepository;
import com.ferreteria.ferreteria_backend.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private PasswordEncoder passwordEncoder;

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthDTO dto) {
        if (dto == null || dto.nombreUsuario() == null || dto.contrasena() == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Usuario y contraseña requeridos"));
        }

        String username = dto.nombreUsuario().trim();
        return usuarioRepository.findByNombreUsuario(username)
            .filter(u -> passwordEncoder.matches(dto.contrasena(), u.getContrasena()))
            .map(u -> {
                String rol = u.getRol().getTipoRol();
                Map<String, Object> response = new HashMap<>();
                response.put("token", jwtUtil.generarToken(u.getNombreUsuario(), rol, u.getIdUsuario()));
                response.put("idUsuario", u.getIdUsuario());
                response.put("nombreUsuario", u.getNombreUsuario());
                response.put("nombreCompleto", u.getNombreCompleto());
                response.put("rol", rol);
                return ResponseEntity.ok(response);
            })
            .orElseGet(() -> ResponseEntity.status(401).body(Map.of("error", "Credenciales incorrectas")));
    }
}