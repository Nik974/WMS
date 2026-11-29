import {Component, inject} from '@angular/core';
import {DatePipe} from '@angular/common';
import {MAT_DIALOG_DATA, MatDialogModule} from '@angular/material/dialog';
import {MatButtonModule} from '@angular/material/button';
import {MatIconModule} from '@angular/material/icon';
import {AppNotification} from './notification.service';

@Component({
  selector: 'app-notification-dialog',
  standalone: true,
  imports: [DatePipe, MatDialogModule, MatButtonModule, MatIconModule],
  template: `
    <h2 mat-dialog-title>{{ n.title }}</h2>

    <mat-dialog-content>
      <p class="text">{{ n.message }}</p>
      <p class="time">{{ n.createdAt | date: 'dd.MM.yyyy HH:mm:ss' }}</p>
    </mat-dialog-content>

    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close type="button">Close</button>
      @if (n.link) {
        <button mat-flat-button [mat-dialog-close]="n.link" type="button">
          <mat-icon>open_in_new</mat-icon>
          Open
        </button>
      }
    </mat-dialog-actions>
  `,
  styles: `
    .text {
      margin: 0 0 12px;
      white-space: pre-line;
    }

    .time {
      margin: 0;
      font: var(--mat-sys-body-small);
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class NotificationDialog {
  n: AppNotification = inject(MAT_DIALOG_DATA);
}
