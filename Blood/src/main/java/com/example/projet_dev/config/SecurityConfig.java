package com.example.projet_dev.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import com.example.projet_dev.repository.UtilisateurRepository;
import com.example.projet_dev.entity.Utilisateur;
import lombok.RequiredArgsConstructor;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Le backend est un "resource server" : il ne gère aucun mot de passe,
 * il valide uniquement le JWT émis par Keycloak.
 *
 * Keycloak valide uniquement le JWT. Les rôles applicatifs sont chargés depuis la base via le claim sub/email.
 *
 * >>> POUR LES COLLÈGUES (Centre de don / Donneur) : pour ouvrir un endpoint à votre acteur,
 * >>> ajoutez une ligne dans la section "ACCÈS PAR ACTEUR" ci-dessous, AVANT la règle
 * >>> ".requestMatchers("/api/**").hasRole("ADMIN")". Exemple :
 * >>>   .requestMatchers("/api/centres/*\/stocks/**").hasAnyRole("ADMIN", "CENTRE_DON")
 * >>> Pour limiter un centre/donneur à SES données : @PreAuthorize("@access.selfOrAdmin(#id)")
 * >>> sur la méthode du controller (voir HopitalController).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final UtilisateurRepository utilisateurRepository;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())                       // API stateless + Bearer token
                .cors(Customizer.withDefaults())                    // utilise CorsConfig
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()

                        // Profil de l'utilisateur connecté : les 4 acteurs
                        .requestMatchers("/api/me", "/api/me/**").hasAnyRole("ADMIN", "HOPITAL", "CENTRE_DON", "DONNEUR")

                        // ================= ACCÈS PAR ACTEUR =================

                        // --- Hôpital ---
                        // Espace hôpital : l'admin OU l'hôpital concerné
                        // (le "est-ce bien mon hôpital ?" est vérifié par @PreAuthorize dans HopitalController)
                        .requestMatchers(HttpMethod.GET, "/api/hopitaux/*").hasAnyRole("ADMIN", "HOPITAL")
                        .requestMatchers(HttpMethod.GET, "/api/hopitaux/*/patients").hasAnyRole("ADMIN", "HOPITAL")
                        .requestMatchers("/api/hopitaux/*/demandes").hasAnyRole("ADMIN", "HOPITAL")

                        // --- Centre de don ---
                        // Demandes, rendez-vous et dons : l'admin OU le centre concerné
                        // (le "est-ce bien mon centre ?" est vérifié par @PreAuthorize dans CentreDeDonController)
                        .requestMatchers(HttpMethod.GET, "/api/centres/*/stocks").hasAnyRole("ADMIN", "CENTRE_DON")
                        .requestMatchers(HttpMethod.PUT, "/api/centres/*/stocks").hasAnyRole("ADMIN", "CENTRE_DON")
                        .requestMatchers("/api/centres/*/demandes", "/api/centres/*/demandes/*").hasAnyRole("ADMIN", "CENTRE_DON")
                        .requestMatchers("/api/centres/*/rendez-vous", "/api/centres/*/rendez-vous/**").hasAnyRole("ADMIN", "CENTRE_DON")
                        .requestMatchers("/api/centres/*/creneaux", "/api/centres/*/creneaux/*", "/api/centres/*/appels").hasAnyRole("ADMIN", "CENTRE_DON")
                        // Le centre consulte la liste des donneurs
                        .requestMatchers(HttpMethod.GET, "/api/donneurs", "/api/donneurs/disponibles").hasAnyRole("ADMIN", "CENTRE_DON")

                        // --- Donneur ---
                        // (le "est-ce bien moi ?" est vérifié par @PreAuthorize dans DonneurController)
                        .requestMatchers(HttpMethod.GET, "/api/centres").hasAnyRole("ADMIN", "CENTRE_DON", "DONNEUR")
                        .requestMatchers(HttpMethod.PUT, "/api/donneurs/*/profil").hasAnyRole("ADMIN", "DONNEUR")
                        .requestMatchers(HttpMethod.GET, "/api/donneurs/*/eligibilite", "/api/donneurs/*/historique").hasAnyRole("ADMIN", "CENTRE_DON", "DONNEUR")
                        .requestMatchers("/api/donneurs/*/rendez-vous", "/api/donneurs/*/rendez-vous/**").hasAnyRole("ADMIN", "CENTRE_DON", "DONNEUR")
                        .requestMatchers("/api/donneurs/*/appels", "/api/donneurs/*/appels/**").hasAnyRole("ADMIN", "DONNEUR")

                        // Tout le reste de l'API : administrateur uniquement (pour l'instant)
                        .requestMatchers("/api/**").hasRole("ADMIN")

                        .anyRequest().denyAll()
                )
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtConverter()))
                );
        return http.build();
    }

    @Value("${app.cors.allowed-origins}")
    private String[] allowedOrigins;

    /**
     * CORS au niveau Spring Security : le preflight (OPTIONS) doit être traité AVANT
     * l'authentification JWT. (Le CorsConfig existant reste en place, il n'est plus suffisant seul.)
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.asList(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    /** Les autorités Spring sont calculées depuis le rôle stocké en base, jamais depuis realm_access. */
    private JwtAuthenticationConverter keycloakJwtConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            String subject = jwt.getSubject();
            String email = jwt.getClaimAsString("email");
            Utilisateur user = subject == null ? null : utilisateurRepository.findByKeycloakId(subject).orElse(null);
            if (user == null && email != null) {
                user = utilisateurRepository.findByEmailIgnoreCase(email).orElse(null);
                // Une adresse déjà liée à une autre identité Keycloak ne doit pas suffire à s'authentifier.
                if (user != null && user.getKeycloakId() != null && !user.getKeycloakId().equals(subject)) {
                    return List.of();
                }
            }
            String role = user == null ? "DONNEUR" : user.getRole();
            List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
            return authorities;
        });
        return converter;
    }
}
