package com.example.projet_dev.service;

import com.example.projet_dev.entity.Donneur;
import com.example.projet_dev.entity.Utilisateur;
import com.example.projet_dev.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service("access")
@RequiredArgsConstructor
public class AccessService {
    private final UtilisateurRepository repository;

    /** Le profil et son rôle viennent de Supabase. Un compte Keycloak nouvellement inscrit devient DONNEUR. */

    public Utilisateur currentUser() {
        Jwt jwt = currentJwt();

        String subject = jwt.getSubject();
        String email = jwt.getClaimAsString("email");

        // Diagnostic Keycloak
        System.out.println("===== KEYCLOAK DEBUG =====");
        System.out.println("SUB: " + subject);
        System.out.println("EMAIL: " + email);
        System.out.println("CLAIMS: " + jwt.getClaims().keySet());
        System.out.println("==========================");

        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Le token Keycloak ne contient pas sub"
            );
        }

        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Le token Keycloak ne contient pas email"
            );
        }

        return repository.findByKeycloakId(subject).orElseGet(() -> {
            Utilisateur existing =
                    repository.findByEmailIgnoreCase(email).orElse(null);

            if (existing != null) {
                if (existing.getKeycloakId() != null
                        && !existing.getKeycloakId().equals(subject)) {
                    throw new ResponseStatusException(
                            HttpStatus.FORBIDDEN,
                            "Ce compte base de données est déjà lié à une autre identité Keycloak"
                    );
                }

                existing.setKeycloakId(subject);
                return repository.save(existing);
            }

            Donneur donor = new Donneur();
            donor.setKeycloakId(subject);
            donor.setEmail(email);
            donor.setNom(displayName(jwt, email));

            try {
                return repository.save(donor);
            } catch (DataIntegrityViolationException ex) {
                return repository.findByKeycloakId(subject)
                        .or(() -> repository.findByEmailIgnoreCase(email))
                        .orElseThrow(() -> ex);
            }
        });
    }


    public boolean selfOrAdmin(Long id) {
        Utilisateur current = currentUser();
        return "ADMIN".equals(current.getRole()) || current.getId().equals(id);
    }

    private static String displayName(Jwt jwt, String email) {
        String name = jwt.getClaimAsString("name");
        if (name == null || name.isBlank()) name = jwt.getClaimAsString("preferred_username");
        return name == null || name.isBlank() ? email.substring(0, email.indexOf('@') > 0 ? email.indexOf('@') : email.length()) : name;
    }

    private static Jwt currentJwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) return jwt;
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Non authentifié");
    }
}
