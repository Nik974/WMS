import {inject, Injectable, signal} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {Subscription, switchMap, timer} from 'rxjs';
import {AuthService} from '../auth/auth.service';

export interface AppNotification {
  id: number;
  type: string;
  title: string;
  message: string;
  link: string | null;
  read: boolean;
  createdAt: string;
}

@Injectable({providedIn: 'root'})
export class NotificationService {
  private http = inject(HttpClient);
  private auth = inject(AuthService);
  private url = '/api/v1/notifications';
  private sub: Subscription | null = null;

  items = signal<AppNotification[]>([]);
  unread = signal(0);

  start() {
    if (this.sub || !this.auth.isLoggedIn()) return;
    this.sub = timer(0, 30_000)
      .pipe(switchMap(() => this.http.get<AppNotification[]>(this.url)))
      .subscribe({
        next: (list) => {
          this.items.set(list ?? []);
          this.unread.set((list ?? []).filter((n) => !n.read).length);
        },
        error: () => {
        },
      });
  }

  stop() {
    this.sub?.unsubscribe();
    this.sub = null;
    this.items.set([]);
    this.unread.set(0);
  }

  markRead(n: AppNotification) {
    if (n.read) return;
    this.http.post<void>(`${this.url}/${n.id}/read`, null).subscribe(() => {
      this.items.update((l) => l.map((x) => (x.id === n.id ? {...x, read: true} : x)));
      this.unread.update((c) => Math.max(0, c - 1));
    });
  }

  markAllRead() {
    this.http.post<void>(`${this.url}/read-all`, null).subscribe(() => {
      this.items.update((l) => l.map((x) => ({...x, read: true})));
      this.unread.set(0);
    });
  }
}
