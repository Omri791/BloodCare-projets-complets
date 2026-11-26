import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';

@Component({standalone:true,imports:[CommonModule, RouterLink],templateUrl:'./login.component.html',styleUrl:'./login.component.css'})
export class LoginComponent implements OnInit {
  error = '';
  constructor(public auth:AuthService, private router:Router) {}

  async ngOnInit() {
    if (this.auth.isLoggedIn()) {
      const profile = await this.auth.loadProfile(true);
      if (profile) await this.router.navigateByUrl(this.auth.dashboardLink());
      else this.error = 'Connexion Keycloak réussie, mais profil introuvable dans la base ou API indisponible.';
    } else {
      this.login();
    }
  }

  login() { void this.auth.login('/dashboard'); }
}
