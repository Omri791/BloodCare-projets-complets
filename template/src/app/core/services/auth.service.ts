import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import Keycloak from 'keycloak-js';
import { User, UserRole } from '../../shared/models/user.model';
import { APP_CONFIG } from '../config/app-config';

/** Profil applicatif provenant de Supabase via GET /api/me. */
interface MeProfile {
  id: number;
  nom: string;
  email: string;
  role: 'ADMIN' | 'HOPITAL' | 'CENTRE_DON' | 'DONNEUR';
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly keycloak = new Keycloak(APP_CONFIG.keycloak);
  private profile: MeProfile | null = null;
  private profileLoading: Promise<MeProfile | null> | null = null;

  /** Keycloak authentifie; le profil et le rôle sont ensuite lus dans la base via Spring. */
  
async init(): Promise<void> {
  try {
    await this.keycloak.init({
      onLoad: 'check-sso',
      pkceMethod: 'S256',
      silentCheckSsoRedirectUri:
        `${window.location.origin}/silent-check-sso.html`
    });

    // Diagnostic du token Keycloak
    console.log('===== KEYCLOAK ANGULAR DEBUG =====');
    console.log('Authenticated:', this.keycloak.authenticated);
    console.log('Access token sub:', this.keycloak.tokenParsed?.sub);
    console.log('Access token email:', this.keycloak.tokenParsed?.['email']);
    console.log(
      'Access token claims:',
      Object.keys(this.keycloak.tokenParsed || {})
    );
    console.log('==================================');

    if (this.isLoggedIn()) {
      await this.loadProfile();
    }

  } catch (e) {
    console.error('Initialisation authentification impossible', e);
  }
}


  isLoggedIn(): boolean { return this.keycloak.authenticated === true; }

  login(path = '/dashboard'): Promise<void> {
  return this.keycloak.login({
    redirectUri: window.location.origin + path,
    scope: 'openid profile email'
  });
}

  async logout(): Promise<void> {
    this.profile = null;
    await this.keycloak.logout({ redirectUri: window.location.origin });
  }

  async getToken(): Promise<string | undefined> {
    if (!this.isLoggedIn()) return undefined;
    try {
      await this.keycloak.updateToken(30);
      return this.keycloak.token;
    } catch {
      await this.login(window.location.pathname);
      return undefined;
    }
  }

  register(path = '/dashboard'): Promise<void> {
    return this.keycloak.register({ redirectUri: window.location.origin + path });
  }

  /** Recharge le profil pour appliquer immédiatement les changements de rôle effectués en base. */
  async loadProfile(force = false): Promise<MeProfile | null> {
    if (!this.isLoggedIn()) { this.profile = null; return null; }
    if (this.profile && !force) return this.profile;
    if (this.profileLoading) return this.profileLoading;

    this.profileLoading = (async () => {
      try {
        this.profile = await firstValueFrom(this.http.get<MeProfile>(`${APP_CONFIG.apiUrl}/me`));
        return this.profile;
      } catch (error) {
        console.error('Impossible de charger le profil depuis la base', error);
        this.profile = null;
        return null;
      } finally {
        this.profileLoading = null;
      }
    })();
    return this.profileLoading;
  }

  /** Rôle issu exclusivement du champ role renvoyé par /api/me (base Supabase). */
  role(): UserRole | null {
    switch (this.profile?.role) {
      case 'ADMIN': return 'ADMIN';
      case 'HOPITAL': return 'HOSPITAL';
      case 'CENTRE_DON': return 'CENTER';
      case 'DONNEUR': return 'DONOR';
      default: return null;
    }
  }

  user(): User | null {
    const p = this.profile;
    const role = this.role();
    if (!p || !role) return null;
    return { id: p.id, firstName: p.nom ?? '', lastName: '', email: p.email, role };
  }

  dashboardLink(): string {
    switch (this.role()) {
      case 'ADMIN': return '/dashboard/admin';
      case 'HOSPITAL': return '/dashboard/hospital';
      case 'CENTER': return '/dashboard/center';
      case 'DONOR': return '/dashboard/donor';
      default: return '/';
    }
  }
}
