package com.mardique.programacion.service;

import com.mardique.programacion.repository.UsuarioRepository;
import com.mardique.programacion.security.ActualUsuario;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor
public class ClaveService {
    private final UsuarioRepository usuarios;
    private final ActualUsuario actual;
    private final PasswordEncoder encoder;
    private final com.mardique.programacion.audit.AuditoriaService auditoria;
    @Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public void cambiar(String anterior,String nueva,String confirmacion) {
        var usuario=usuarios.findById(actual.principal().usuarioId()).orElseThrow();
        if(anterior==null || !encoder.matches(anterior,usuario.getPasswordHash()))
            throw new IllegalArgumentException("La contraseña actual no es correcta.");
        if(nueva==null || nueva.codePointCount(0,nueva.length())<12 || nueva.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72
                || nueva.isBlank() || nueva.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Use una contraseña de al menos 12 caracteres y máximo 72 bytes, sin caracteres de control.");
        if(!nueva.equals(confirmacion)) throw new IllegalArgumentException("Las contraseñas nuevas no coinciden.");
        if(encoder.matches(nueva,usuario.getPasswordHash())) throw new IllegalArgumentException("La nueva contraseña debe ser diferente de la actual.");
        usuario.setPasswordHash(encoder.encode(nueva));
        usuarios.saveAndFlush(usuario);
        auditoria.registrar(com.mardique.programacion.audit.RegistroAuditoria.de(
            com.mardique.programacion.audit.AccionAuditada.EDITAR,com.mardique.programacion.audit.EntidadAuditada.USUARIO)
            .entidadId(usuario.getId()).motivo("Contraseña cambiada por su titular; sesiones anteriores revocadas"));
    }
}
