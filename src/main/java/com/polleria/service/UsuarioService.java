package com.polleria.service;

import com.polleria.dto.request.UsuarioRequest;
import com.polleria.dto.response.RolResponse;
import com.polleria.dto.response.UsuarioResponse;
import com.polleria.enums.NombreRol;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.exception.ResourceNotFoundException;
import com.polleria.mapper.UsuarioMapper;
import com.polleria.model.Rol;
import com.polleria.model.Usuario;
import com.polleria.repository.RolRepository;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.SecurityUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final UsuarioMapper usuarioMapper;
    private final SecurityUtils securityUtils;

    public UsuarioService(
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository,
            PasswordEncoder passwordEncoder,
            UsuarioMapper usuarioMapper,
            SecurityUtils securityUtils) {
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.usuarioMapper = usuarioMapper;
        this.securityUtils = securityUtils;
    }

    @Transactional(readOnly = true)
    public List<RolResponse> listarRoles() {
        return rolRepository.findAll().stream()
                .map(usuarioMapper::toRolResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UsuarioResponse> listarUsuarios(NombreRol rolFiltro) {
        List<Usuario> usuarios = (rolFiltro != null)
                ? usuarioRepository.findByRolNombreOrderByApellidosAscNombresAsc(rolFiltro)
                : usuarioRepository.findAllByOrderByCreadoEnDesc();
        return usuarios.stream()
                .map(usuarioMapper::toUsuarioResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public UsuarioResponse obtenerPorId(Long id) {
        Usuario usuario = buscarEntidadPorId(id);
        return usuarioMapper.toUsuarioResponse(usuario);
    }

    @Transactional
    public UsuarioResponse crearUsuario(UsuarioRequest request) {
        if (request.password() == null || request.password().isBlank()) {
            throw new BusinessRuleException("La contraseña es obligatoria al crear un nuevo usuario.");
        }

        String emailNormalizado = request.email().trim().toLowerCase();
        if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Ya existe un usuario con el correo electrónico: " + emailNormalizado);
        }

        String dniLimpio = limpiarTextoOpcional(request.dni());
        if (dniLimpio != null && usuarioRepository.existsByDni(dniLimpio)) {
            throw new ConflictException("Ya existe un usuario con el documento: " + dniLimpio);
        }

        Rol rol = rolRepository.findByNombre(request.rol())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el rol: " + request.rol()));

        Usuario usuario = new Usuario();
        usuario.setRol(rol);
        usuario.setNombres(request.nombres().trim());
        usuario.setApellidos(request.apellidos().trim());
        usuario.setDni(dniLimpio);
        usuario.setEmail(emailNormalizado);
        usuario.setTelefono(request.telefono().trim());
        usuario.setDireccion(limpiarTextoOpcional(request.direccion()));
        usuario.setPasswordHash(passwordEncoder.encode(request.password()));
        usuario.setActivo(request.activo() != null ? request.activo() : true);

        return usuarioMapper.toUsuarioResponse(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioResponse actualizarUsuario(Long id, UsuarioRequest request) {
        Usuario usuario = buscarEntidadPorId(id);

        String emailNormalizado = request.email().trim().toLowerCase();
        if (!usuario.getEmail().equalsIgnoreCase(emailNormalizado)
                && usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Ya existe otro usuario con el correo electrónico: " + emailNormalizado);
        }

        String dniLimpio = limpiarTextoOpcional(request.dni());
        if (dniLimpio != null && !dniLimpio.equals(usuario.getDni())
                && usuarioRepository.existsByDni(dniLimpio)) {
            throw new ConflictException("Ya existe otro usuario con el documento: " + dniLimpio);
        }

        Rol rol = rolRepository.findByNombre(request.rol())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró el rol: " + request.rol()));

        usuario.setRol(rol);
        usuario.setNombres(request.nombres().trim());
        usuario.setApellidos(request.apellidos().trim());
        usuario.setDni(dniLimpio);
        usuario.setEmail(emailNormalizado);
        usuario.setTelefono(request.telefono().trim());
        usuario.setDireccion(limpiarTextoOpcional(request.direccion()));

        if (request.password() != null && !request.password().isBlank()) {
            usuario.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        if (request.activo() != null) {
            validarAutoDesactivacion(id, request.activo());
            usuario.setActivo(request.activo());
        }

        return usuarioMapper.toUsuarioResponse(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioResponse cambiarEstado(Long id, boolean nuevoEstado) {
        validarAutoDesactivacion(id, nuevoEstado);
        Usuario usuario = buscarEntidadPorId(id);
        usuario.setActivo(nuevoEstado);
        return usuarioMapper.toUsuarioResponse(usuarioRepository.save(usuario));
    }

    private void validarAutoDesactivacion(Long idObjetivo, boolean nuevoEstado) {
        if (!nuevoEstado) {
            securityUtils.obtenerUsuarioActualOpcional().ifPresent(actual -> {
                if (actual.getId().equals(idObjetivo)) {
                    throw new BusinessRuleException("No puede desactivar su propia cuenta en sesión.");
                }
            });
        }
    }

    private Usuario buscarEntidadPorId(Long id) {
        return usuarioRepository.findWithRolById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado con ID: " + id));
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

