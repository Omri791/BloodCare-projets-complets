import { Component } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AdminStore } from '../../admin.store';
import { BackendRole, Utilisateur } from '../../../../shared/models/backend.model';
import { UtilisateurPayload } from '../../admin.service';
import { roleLabel } from '../../../../shared/utils/status.utils';

const EMPTY_FORM: UtilisateurPayload = { nom: '', email: '', password: '', role: 'DONNEUR' };

@Component({
  standalone: true,
  imports: [FormsModule],
  templateUrl: './admin-utilisateurs.component.html'
})
export class AdminUtilisateursComponent {
  readonly roleLabel = roleLabel;
  readonly filters: { value: BackendRole | 'ALL'; label: string }[] = [
    { value: 'ALL', label: 'Tous' },
    { value: 'HOPITAL', label: 'Hôpitaux' },
    { value: 'CENTRE_DON', label: 'Centres' },
    { value: 'DONNEUR', label: 'Donneurs' },
    { value: 'ADMIN', label: 'Admins' }
  ];

  filter: BackendRole | 'ALL' = 'ALL';
  showForm = false;
  editing: Utilisateur | null = null;
  form: UtilisateurPayload = { ...EMPTY_FORM };

  constructor(public store: AdminStore, route: ActivatedRoute) {
    if (route.snapshot.queryParamMap.has('nouveau')) this.ouvrirCreation();
  }

  get filtered() {
    return this.filter === 'ALL' ? this.store.users : this.store.users.filter(u => u.role === this.filter);
  }

  ouvrirCreation() {
    this.editing = null;
    this.form = { ...EMPTY_FORM };
    this.showForm = true;
  }

  modifier(u: Utilisateur) {
    this.editing = u;
    this.form = { nom: u.nom, email: u.email, password: '', role: u.role };
    this.showForm = true;
  }

  enregistrer() {
    const payload: UtilisateurPayload = {
      nom: this.form.nom.trim(),
      email: this.form.email.trim(),
      role: this.form.role
    };
    if (this.form.password?.trim()) payload.password = this.form.password;

    if (this.editing) {
      this.store.modifierUtilisateur(this.editing, payload, () => this.fermerForm());
    } else {
      if (!this.form.password?.trim()) return;
      payload.password = this.form.password;
      this.store.creerUtilisateur(payload, () => {
        this.filter = payload.role;
        this.fermerForm();
      });
    }
  }

  fermerForm() {
    this.showForm = false;
    this.editing = null;
    this.form = { ...EMPTY_FORM };
  }

  supprimer(u: Utilisateur) {
    if (!confirm(`Supprimer ${u.nom} (${u.email}) ?`)) return;
    this.store.supprimerUtilisateur(u);
  }
}
