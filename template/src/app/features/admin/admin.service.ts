import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiService } from '../../core/services/api.service';
import { CentreDeDon, DemandeDeSang, Hopital, Utilisateur } from '../../shared/models/backend.model';
import { BackendRole } from '../../shared/models/backend.model';

export type UtilisateurPayload = {
  nom: string;
  email: string;
  password?: string;
  role: BackendRole;
};

@Injectable({ providedIn: 'root' })
export class AdminService {
  constructor(private api: ApiService) {}

  utilisateurs(): Observable<Utilisateur[]> { return this.api.get<Utilisateur[]>('/utilisateurs'); }
  admins(): Observable<Utilisateur[]> { return this.api.get<Utilisateur[]>('/admins'); }
  hopitaux(): Observable<Hopital[]> { return this.api.get<Hopital[]>('/hopitaux'); }
  centres(): Observable<CentreDeDon[]> { return this.api.get<CentreDeDon[]>('/centres'); }
  demandesEnAttente(): Observable<DemandeDeSang[]> { return this.api.get<DemandeDeSang[]>('/demandes?statut=EN_ATTENTE'); }

  private toBackend(payload: Partial<UtilisateurPayload>) {
    const body: Record<string, unknown> = { nom: payload.nom, email: payload.email };
    if (payload.password?.trim()) body['motDePasse'] = payload.password;
    return body;
  }

  /** Un formulaire commun, mais chaque rôle est enregistré dans sa ressource métier. */
  creerUtilisateur(payload: UtilisateurPayload): Observable<Utilisateur> {
    const body = this.toBackend(payload);
    switch (payload.role) {
      case 'HOPITAL': return this.api.post<Hopital>('/hopitaux', body);
      case 'CENTRE_DON': return this.api.post<CentreDeDon>('/centres', body);
      case 'DONNEUR': return this.api.post<Utilisateur>('/donneurs', body);
      case 'ADMIN': return this.api.post<Utilisateur>('/admins', body);
      default: throw new Error('Rôle non autorisé pour cette création.');
    }
  }

  modifierUtilisateur(id: number, role: BackendRole, payload: Partial<UtilisateurPayload>): Observable<Utilisateur> {
    const body = this.toBackend(payload);
    switch (role) {
      case 'HOPITAL': return this.api.put<Hopital>(`/hopitaux/${id}`, body);
      case 'CENTRE_DON': return this.api.put<CentreDeDon>(`/centres/${id}`, body);
      case 'DONNEUR': return this.api.put<Utilisateur>(`/donneurs/${id}`, body);
      case 'ADMIN': return this.api.put<Utilisateur>(`/admins/${id}`, body);
      default: throw new Error('Modification non autorisée pour ce rôle.');
    }
  }

  supprimerUtilisateur(id: number, role: BackendRole): Observable<void> {
    const resource: Partial<Record<BackendRole, string>> = {
      ADMIN: 'admins', HOPITAL: 'hopitaux', CENTRE_DON: 'centres', DONNEUR: 'donneurs'
    };
    const endpoint = resource[role];
    if (!endpoint) throw new Error(`Suppression impossible pour le rôle ${role}`);
    return this.api.delete<void>(`/${endpoint}/${id}`);
  }
}
