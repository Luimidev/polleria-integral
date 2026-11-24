package com.polleria.service;

import com.polleria.dto.request.LoginRequest;
import com.polleria.dto.request.RegistroClienteRequest;
import com.polleria.dto.response.AuthResponse;
import com.polleria.enums.NombreRol;
import com.polleria.exception.BusinessRuleException;
import com.polleria.exception.ConflictException;
import com.polleria.mapper.UsuarioMapper;
import com.polleria.model.Rol;
import com.polleria.model.Usuario;
import com.polleria.repository.RolRepository;
import com.polleria.repository.UsuarioRepository;
import com.polleria.security.CustomUserDetails;
import com.polleria.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final UsuarioMapper usuarioMapper;
    private final SecurityUtils securityUtils;

    public AuthService(
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository,
            PasswordEncoder passwordEncoder,
            UsuarioMapper usuarioMapper,
            SecurityUtils securityUtils) {
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.usuarioMapper = usuarioMapper;
        this.securityUtils = securityUtils;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String emailNormalizado = request.email().trim().toLowerCase();
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(emailNormalizado, request.password())
        );

        guardarAutenticacionEnSesion(authentication, httpRequest, httpResponse);
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        return usuarioMapper.toAuthResponse(userDetails);
    }

    @Transactional
    public AuthResponse registrarCliente(
            RegistroClienteRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        String emailNormalizado = request.email().trim().toLowerCase();
        if (usuarioRepository.existsByEmailIgnoreCase(emailNormalizado)) {
            throw new ConflictException("Ya existe una cuenta registrada con el correo electrónico: " + emailNormalizado);
        }

        String dniLimpio = limpiarTextoOpcional(request.dni());
        if (dniLimpio != null && usuarioRepository.existsByDni(dniLimpio)) {
            throw new ConflictException("Ya existe un usuario registrado con el documento: " + dniLimpio);
        }

        Rol rolCliente = rolRepository.findByNombre(NombreRol.CLIENTE)
                .orElseGet(() -> rolRepository.save(new Rol(
                        NombreRol.CLIENTE,
                        "Cliente registrado para pedidos online (delivery/recojo) y reservas de mesa"
                )));

        Usuario nuevoCliente = new Usuario();
        nuevoCliente.setRol(rolCliente);
        nuevoCliente.setNombres(request.nombres().trim());
        nuevoCliente.setApellidos(request.apellidos().trim());
        nuevoCliente.setDni(dniLimpio);
        nuevoCliente.setEmail(emailNormalizado);
        nuevoCliente.setTelefono(request.telefono().trim());
        nuevoCliente.setDireccion(limpiarTextoOpcional(request.direccion()));
        nuevoCliente.setPasswordHash(passwordEncoder.encode(request.password()));
        nuevoCliente.setActivo(true);

        Usuario guardado = usuarioRepository.save(nuevoCliente);

        CustomUserDetails userDetails = new CustomUserDetails(guardado);
        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities()
        );
        guardarAutenticacionEnSesion(authToken, httpRequest, httpResponse);

        return usuarioMapper.toAuthResponse(userDetails);
    }

    @Transactional(readOnly = true)
    public AuthResponse obtenerSesionActual() {
        CustomUserDetails actual = securityUtils.obtenerUsuarioActualOpcional()
                .orElseThrow(() -> new BusinessRuleException("No existe una sesión activa."));
        return usuarioMapper.toAuthResponse(actual);
    }

    public void logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        SecurityContextHolder.clearContext();
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private void guardarAutenticacionEnSesion(
            Authentication authentication,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);
    }

    private String limpiarTextoOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }
}

