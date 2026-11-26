package com.example.projet_dev.service;


import com.example.projet_dev.entity.Admin;
import com.example.projet_dev.repository.AdminRepository;
import com.example.projet_dev.repository.UtilisateurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final AdminRepository repository;
    private final UtilisateurRepository utilisateurRepository;
    private final KeycloakIdentityService keycloak;

    public List<Admin> findAll() {
        return repository.findAll();
    }

    public Admin findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Admin introuvable"));
    }

    public Admin create(Admin admin) {
        if (utilisateurRepository.existsByEmail(admin.getEmail())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email déjà utilisé");
        }
        admin.setId(null);
        String keycloakId = keycloak.createAccount(admin.getEmail(), admin.getNom(), admin.getMotDePasse(), "ADMIN");
        admin.setKeycloakId(keycloakId);
        admin.replacePasswordWithPlaceholder();
        return repository.save(admin);
    }

    public Admin update(Long id, Admin data) {
        Admin admin = findById(id);
        String ancienEmail = admin.getEmail();
        admin.setNom(data.getNom());
        admin.setEmail(data.getEmail());
        String keycloakId = keycloak.updateAccount(admin.getKeycloakId(), ancienEmail, admin.getEmail(), admin.getNom(), data.getMotDePasse(), "ADMIN");
        admin.setKeycloakId(keycloakId);
        admin.replacePasswordWithPlaceholder();
        return repository.save(admin);
    }

    public void delete(Long id) {
        Admin current = findById(id);
        keycloak.deleteAccount(current.getKeycloakId(), current.getEmail());
        repository.delete(current);
    }
}
