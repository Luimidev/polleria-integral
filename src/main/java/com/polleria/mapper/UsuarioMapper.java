package com.polleria.mapper;

import com.polleria.dto.response.AuthResponse;
import com.polleria.dto.response.RolResponse;
import com.polleria.dto.response.UsuarioResponse;
import com.polleria.enums.NombreRol;
import com.polleria.model.Rol;
import com.polleria.model.Usuario;
import com.polleria.security.CustomUserDetails;
import org.springframework.stereotype.Component;

@Component
public class UsuarioMapper {

    public RolResponse toRolResponse(Rol rol) {
        if (rol == null) {
            return null;
        }
        return new RolResponse(
                rol.getId(),
                rol.getNombre(),
                rol.getDescripcion()
        );
    }

    public UsuarioResponse toUsuarioResponse(Usuario usuario) {
        if (usuario == null) {
            return null;
        }
        String nombreCompleto = (usuario.getNombres() + " " + usuario.getApellidos()).trim();
        return new UsuarioResponse(
                usuario.getId(),
                usuario.getRol() != null ? usuario.getRol().getNombre() : null,
                usuario.getNombres(),
                usuario.getApellidos(),
                nombreCompleto,
                usuario.getDni(),
                usuario.getEmail(),
                usuario.getTelefono(),
                usuario.getDireccion(),
                usuario.getActivo(),
                usuario.getCreadoEn(),
                usuario.getActualizadoEn()
        );
    }

    public AuthResponse toAuthResponse(CustomUserDetails userDetails) {
        if (userDetails == null) {
            return null;
        }
        return new AuthResponse(
                userDetails.getId(),
                userDetails.getNombres(),
                userDetails.getApellidos(),
                userDetails.getNombreCompleto(),
                userDetails.getEmail(),
                userDetails.getTelefono(),
                userDetails.getDireccion(),
                userDetails.getRol(),
                resolverRutaDestinoPorRol(userDetails.getRol())
        );
    }

    public AuthResponse toAuthResponse(Usuario usuario) {
        if (usuario == null) {
            return null;
        }
        NombreRol rol = usuario.getRol().getNombre();
        return new AuthResponse(
                usuario.getId(),
                usuario.getNombres(),
                usuario.getApellidos(),
                (usuario.getNombres() + " " + usuario.getApellidos()).trim(),
                usuario.getEmail(),
                usuario.getTelefono(),
                usuario.getDireccion(),
                rol,
                resolverRutaDestinoPorRol(rol)
        );
    }

    public String resolverRutaDestinoPorRol(NombreRol rol) {
        if (rol == null) {
            return "/index.html";
        }
        return switch (rol) {
            case ADMIN -> "/admin/index.html";
            case MOZO -> "/mozo/index.html";
            case COCINERO -> "/cocina/index.html";
            case REPARTIDOR -> "/delivery/index.html";
            case CLIENTE -> "/cliente/index.html";
            case CAJERO -> "/cajero/index.html";
        };
    }
}

