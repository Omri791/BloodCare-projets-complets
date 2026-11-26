import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AdminStore } from '../../admin.store';

@Component({
  standalone: true,
  imports: [RouterLink],
  templateUrl: './admin-centres.component.html'
})
export class AdminCentresComponent {
  constructor(public store: AdminStore) {}
}
