import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AdminStore } from '../../admin.store';

@Component({
  standalone: true,
  imports: [RouterLink],
  templateUrl: './admin-hopitaux.component.html'
})
export class AdminHopitauxComponent {
  constructor(public store: AdminStore) {}
}
