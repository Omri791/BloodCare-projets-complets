import { Injectable } from '@angular/core';
import { catchError, forkJoin, of } from 'rxjs';
import { AdminService, UtilisateurPayload } from './admin.service';
import { AuthService } from '../../core/services/auth.service';
import { DashboardStore } from '../../shared/state/dashboard-store';
import { BackendRole, CentreDeDon, DemandeDeSang, Hopital, Utilisateur } from '../../shared/models/backend.model';

@Injectable()
export class AdminStore extends DashboardStore {
  users: Utilisateur[] = [];
  hopitaux: Hopital[] = [];
  centres: CentreDeDon[] = [];
  demandesEnAttente: DemandeDeSang[] = [];
  private loaded = false;

  constructor(private service: AdminService, private auth: AuthService) { super(); }

  get ready() { return this.loaded; }
  get displayName() {
    const u = this.auth.user();
    return u ? `${u.firstName} ${u.lastName}`.trim() || u.email : '';
  }

  load() {
    this.loading = true;
    this.error = '';
    forkJoin({
      users: this.service.utilisateurs(),
      admins: this.service.admins().pipe(catchError(() => of([] as Utilisateur[]))),
      hopitaux: this.service.hopitaux(),
      centres: this.service.centres().pipe(catchError(() => of([] as CentreDeDon[]))),
      attente: this.service.demandesEnAttente().pipe(catchError(() => of([] as DemandeDeSang[])))
    }).subscribe({
      next: r => {
        this.users = [...r.users.filter(u => u.role !== 'ADMIN'), ...r.admins.map(a => ({ ...a, role: 'ADMIN' as BackendRole }))];
        this.hopitaux = r.hopitaux;
        this.centres = r.centres;
        this.demandesEnAttente = r.attente;
        this.loaded = true;
        this.loading = false;
      },
      error: () => this.fail('Impossible de charger les données (backend démarré ? rôle ADMIN ?).')
    });
  }

  creerUtilisateur(payload: UtilisateurPayload, done?: () => void) {
    this.run(this.service.creerUtilisateur(payload), created => {
      this.message = `${created.nom} (${created.role}) a été créé.`;
      this.load();
      done?.();
    }, e => e.status === 409 ? 'Cet email est déjà utilisé.' : 'La création a échoué. Vérifiez les champs et le endpoint backend.');
  }

  modifierUtilisateur(user: Utilisateur, payload: Partial<UtilisateurPayload>, done?: () => void) {
    this.run(this.service.modifierUtilisateur(user.id, user.role, payload), updated => {
      this.message = `${updated.nom || user.nom} a été modifié.`;
      this.load();
      done?.();
    }, e => e.status === 409 ? 'Cet email est déjà utilisé.' : 'La modification a échoué. Vérifiez le endpoint PUT du backend.');
  }

  supprimerUtilisateur(u: Utilisateur) {
    this.run(this.service.supprimerUtilisateur(u.id, u.role), () => {
      this.message = `${u.nom} a été supprimé.`;
      this.load();
    }, () => 'La suppression a échoué.');
  }
}
