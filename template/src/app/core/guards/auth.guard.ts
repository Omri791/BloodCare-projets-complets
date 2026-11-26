import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';
import { UserRole } from '../../shared/models/user.model';

/** Vérifie la session Keycloak puis autorise selon le rôle chargé depuis la base. */
export const authGuard: CanActivateFn = async (route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!auth.isLoggedIn()) {
    void auth.login(state.url);
    return false;
  }

  const profile = await auth.loadProfile(true);
  if (!profile) return router.createUrlTree(['/']);

  const allowed = route.data['roles'] as UserRole[] | undefined;
  const role = auth.role();
  if (allowed && (!role || !allowed.includes(role))) {
    return router.createUrlTree([auth.dashboardLink()]);
  }
  return true;
};

/** /dashboard redirige selon le rôle renvoyé par /api/me. */
export const dashboardRedirectGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (!auth.isLoggedIn()) {
    void auth.login(state.url);
    return false;
  }
  const profile = await auth.loadProfile(true);
  if (!profile) return router.createUrlTree(['/']);
  return router.createUrlTree([auth.dashboardLink()]);
};
