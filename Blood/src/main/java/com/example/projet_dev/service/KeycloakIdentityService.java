package com.example.projet_dev.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/** Synchronise les identités et les rôles applicatifs avec Keycloak via son Admin REST API.
 * Les secrets Keycloak restent uniquement côté serveur.
 */
@Service
public class KeycloakIdentityService {
    private static final Set<String> APP_ROLES = Set.of("ADMIN", "HOPITAL", "CENTRE_DON", "DONNEUR");
    private final RestTemplate http = new RestTemplate();

    @Value("${app.keycloak.server-url}") private String serverUrl;
    @Value("${app.keycloak.realm}") private String realm;
    @Value("${app.keycloak.admin-client-id}") private String clientId;
    @Value("${app.keycloak.admin-client-secret}") private String clientSecret;

    public String createAccount(String email, String nom, String password, String role) {
        if (password == null || password.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mot de passe obligatoire pour créer le compte Keycloak");
        }
        String token = adminToken();
        String existingId = findUserId(email, token);
        if (existingId != null) {
            updateAccount(existingId, email, email, nom, password, role);
            return existingId;
        }
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("username", email);
        user.put("email", email);
        user.put("firstName", nom);
        user.put("lastName", "");
        user.put("enabled", true);
        user.put("emailVerified", false);
        user.put("credentials", List.of(Map.of("type", "password", "value", password, "temporary", false)));
        ResponseEntity<Void> response = exchange(adminUrl("users"), HttpMethod.POST, user, token, Void.class);
        String location = response.getHeaders().getFirst(HttpHeaders.LOCATION);
        if (location == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Keycloak n'a pas retourné l'identifiant du compte créé");
        String id = location.substring(location.lastIndexOf('/') + 1);
        try {
            synchronizeRole(id, role, token);
            return id;
        } catch (RuntimeException ex) {
            try { exchange(adminUrl("users/" + id), HttpMethod.DELETE, null, token, Void.class); } catch (RuntimeException ignored) {}
            throw ex;
        }
    }

    public String updateAccount(String keycloakId, String oldEmail, String newEmail, String nom, String password, String role) {
        String token = adminToken();
        String id = (keycloakId == null || keycloakId.isBlank()) ? findUserId(oldEmail, token) : keycloakId;
        if (id == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Compte Keycloak introuvable pour " + oldEmail);
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("username", newEmail);
        user.put("email", newEmail);
        user.put("firstName", nom);
        user.put("lastName", "");
        user.put("enabled", true);
        exchange(adminUrl("users/" + id), HttpMethod.PUT, user, token, Void.class);
        if (password != null && !password.isBlank()) {
            Map<String, Object> credential = Map.of("type", "password", "value", password, "temporary", false);
            exchange(adminUrl("users/" + id + "/reset-password"), HttpMethod.PUT, credential, token, Void.class);
        }
        synchronizeRole(id, role, token);
        return id;
    }

    public void deleteAccount(String keycloakId, String email) {
        String token = adminToken();
        String id = (keycloakId == null || keycloakId.isBlank()) ? findUserId(email, token) : keycloakId;
        if (id != null) exchange(adminUrl("users/" + id), HttpMethod.DELETE, null, token, Void.class);
    }

    private void synchronizeRole(String userId, String role, String token) {
        if (!APP_ROLES.contains(role)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rôle applicatif invalide: " + role);
        String mappingsUrl = adminUrl("users/" + userId + "/role-mappings/realm");
        ResponseEntity<List<Map<String, Object>>> current = exchange(mappingsUrl, HttpMethod.GET, null, token,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {});
        List<Map<String, Object>> remove = Optional.ofNullable(current.getBody()).orElse(List.of()).stream()
                .filter(r -> APP_ROLES.contains(String.valueOf(r.get("name")))).toList();
        if (!remove.isEmpty()) exchange(mappingsUrl, HttpMethod.DELETE, remove, token, Void.class);
        ResponseEntity<Map<String, Object>> target = exchange(adminUrl("roles/" + role), HttpMethod.GET, null, token,
                new ParameterizedTypeReference<Map<String, Object>>() {});
        if (target.getBody() == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Rôle Keycloak absent: " + role);
        exchange(mappingsUrl, HttpMethod.POST, List.of(target.getBody()), token, Void.class);
    }

    private String findUserId(String email, String token) {
        String url = adminUrl("users") + "?email=" + encode(email) + "&exact=true";
        ResponseEntity<List<Map<String, Object>>> response = exchange(url, HttpMethod.GET, null, token,
                new ParameterizedTypeReference<List<Map<String, Object>>>() {});
        if (response.getBody() == null) return null;
        return response.getBody().stream().filter(u -> email.equalsIgnoreCase(String.valueOf(u.get("email"))))
                .map(u -> String.valueOf(u.get("id"))).findFirst().orElse(null);
    }

    private String adminToken() {
        String url = serverUrl.replaceAll("/$", "") + "/realms/" + realm + "/protocol/openid-connect/token";
        HttpHeaders headers = new HttpHeaders(); headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials"); form.add("client_id", clientId); form.add("client_secret", clientSecret);
        try {
            Map<String, Object> body = http.exchange(url, HttpMethod.POST, new HttpEntity<>(form, headers), new ParameterizedTypeReference<Map<String, Object>>() {}).getBody();
            Object token = body == null ? null : body.get("access_token");
            if (token == null) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Token admin Keycloak absent");
            return token.toString();
        } catch (HttpStatusCodeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Authentification du client administrateur Keycloak impossible: " + ex.getStatusCode());
        }
    }

    private String adminUrl(String path) { return serverUrl.replaceAll("/$", "") + "/admin/realms/" + realm + "/" + path; }
    private static String encode(String value) { return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8); }

    private <T> ResponseEntity<T> exchange(String url, HttpMethod method, Object body, String token, Class<T> type) {
        return http.exchange(url, method, new HttpEntity<>(body, headers(token)), type);
    }
    private <T> ResponseEntity<T> exchange(String url, HttpMethod method, Object body, String token, ParameterizedTypeReference<T> type) {
        return http.exchange(url, method, new HttpEntity<>(body, headers(token)), type);
    }
    private static HttpHeaders headers(String token) { HttpHeaders h = new HttpHeaders(); h.setBearerAuth(token); h.setContentType(MediaType.APPLICATION_JSON); return h; }
}
