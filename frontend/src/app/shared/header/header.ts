import {Component, inject} from '@angular/core';
import {Router, RouterLink} from '@angular/router';
import {MatToolbarModule} from '@angular/material/toolbar';
import {MatButtonModule} from '@angular/material/button';
import {MatIconModule} from '@angular/material/icon';
import {AuthService} from '../../auth/auth.service';
import {AppNotification, NotificationService} from '../../notifications/notification.service';
import {MatMenuModule} from '@angular/material/menu';
import {MatBadgeModule} from '@angular/material/badge';
import {DatePipe} from '@angular/common';
import {MatDialog} from '@angular/material/dialog';
import {NotificationDialog} from '../../notifications/notification-dialog';

@Component({
  selector: 'app-header',
  standalone: true,
  imports: [MatToolbarModule, MatButtonModule, MatIconModule, RouterLink, MatBadgeModule, MatMenuModule, DatePipe],
  templateUrl: './header.html',
  styles: `
    :host { display: block; }
    .spacer { flex: 1 1 auto; }
    .user {
      margin-right: 8px;
      opacity: .8;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 220px;
    }
    @media (max-width: 560px) { .user { display: none; } }
  `,
})
export class Header {
  auth = inject(AuthService);
  private router = inject(Router);
  notifications = inject(NotificationService);

  constructor() {
    this.notifications.start();
  }
  logout() {
    this.notifications.stop();
    this.auth.logout();
    this.router.navigate(['/login']);
  }

  private dialog = inject(MatDialog);

  open(n: AppNotification) {
    this.notifications.markRead(n);
    this.dialog
      .open(NotificationDialog, {data: n, width: '420px', maxWidth: '92vw'})
      .afterClosed()
      .subscribe((link?: string) => {
        if (link) this.router.navigateByUrl(link);
      });
  }
}
