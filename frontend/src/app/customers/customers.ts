import {AfterViewInit, Component, computed, inject, OnInit, signal, ViewChild} from '@angular/core';
import {FormControl, ReactiveFormsModule} from '@angular/forms';
import {MatTableDataSource, MatTableModule} from '@angular/material/table';
import {MatPaginator, MatPaginatorModule} from '@angular/material/paginator';
import {MatExpansionModule} from '@angular/material/expansion';
import {MatFormFieldModule} from '@angular/material/form-field';
import {MatInputModule} from '@angular/material/input';
import {MatButtonModule} from '@angular/material/button';
import {MatIconModule} from '@angular/material/icon';
import {MatDialog} from '@angular/material/dialog';
import {MatSnackBar} from '@angular/material/snack-bar';
import {Header} from '../shared/header/header';
import {AuthService} from '../auth/auth.service';
import {Customer, CustomerService} from './customer.service';
import {CustomerDialog} from './customer-dialog';
import {CsvColumn, downloadCsv} from '../shared/csv';

export const today = () => new Date().toISOString().slice(0, 10);

@Component({
  selector: 'app-customers',
  standalone: true,
  imports: [
    ReactiveFormsModule, MatTableModule, MatPaginatorModule, MatExpansionModule,
    MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, Header,
  ],
  templateUrl: './customers.html',
  styleUrls: ['./customers.scss'],
})
export class Customers implements OnInit, AfterViewInit {
  private service = inject(CustomerService);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  private auth = inject(AuthService);

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  columns = ['customerName', 'actions'];
  dataSource = new MatTableDataSource<Customer>([]);
  loading = signal(true);
  search = new FormControl('', { nonNullable: true });

  canEdit = computed(() => {
    const role = (this.auth.session()?.role ?? '').toUpperCase().replace('ROLE_', '');
    return role === 'ADMIN' || role === 'MANAGER';
  });

  exportCsv() {
    const cols: CsvColumn<Customer>[] = [
      {header: 'Name', value: (c) => c.customerName},
    ];
    downloadCsv(`customers-${today()}.csv`, cols, this.dataSource.filteredData);
  }
  constructor() {
    this.dataSource.filterPredicate = (c, needle) =>
      !needle || c.customerName.toLowerCase().includes(needle.toLowerCase());

    this.search.valueChanges.subscribe((v) => {
      this.dataSource.filter = v.trim();
      this.paginator?.firstPage();
    });
  }

  ngOnInit() { this.load(); }
  ngAfterViewInit() { this.dataSource.paginator = this.paginator; }

  load() {
    this.loading.set(true);
    this.service.getAll().subscribe({
      next: (list) => { this.dataSource.data = list ?? []; this.loading.set(false); },
      error: () => {
        this.loading.set(false);
        this.snack.open('Failed to load customers', 'OK', { duration: 4000 });
      },
    });
  }

  openDialog(customer?: Customer) {
    this.dialog.open(CustomerDialog, { data: customer ?? null, width: '420px' })
      .afterClosed().subscribe((saved) => {
        if (saved) {
          this.snack.open(customer ? 'Customer updated' : 'Customer created', 'OK', { duration: 3000 });
          this.load();
        }
      });
  }
}
