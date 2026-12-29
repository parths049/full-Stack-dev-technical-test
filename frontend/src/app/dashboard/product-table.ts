import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';

import { ProductPage, Sort, SortField } from '../inventory-api';
import { AgeBar } from './age-bar';

@Component({
  imports: [AgeBar, CurrencyPipe, DatePipe, DecimalPipe],
  selector: 'app-product-table',
  styleUrl: './product-table.scss',
  templateUrl: './product-table.html',
})
export class ProductTable {
  readonly page = input.required<ProductPage>();
  readonly sort = input.required<Sort>();
  /** Ages over the whole inventory, not only this page, so the bars compare across pages. */
  readonly averageAge = input.required<number>();
  readonly oldestAge = input.required<number>();
  readonly loading = input(false);

  readonly sortChange = output<Sort>();
  readonly pageChange = output<number>();
  readonly pageSizeChange = output<number>();

  protected readonly columns: { field: SortField; label: string; numeric?: boolean }[] = [
    { field: 'sku', label: 'Product SKU' },
    { field: 'name', label: 'Product Name' },
    { field: 'category', label: 'Category' },
    { field: 'purchaseDate', label: 'Purchase Date' },
    { field: 'unitPrice', label: 'Unit Price', numeric: true },
    { field: 'quantity', label: 'Quantity', numeric: true },
    { field: 'stockAgeDays', label: 'Stock Age (Days)', numeric: true },
  ];
  protected readonly pageSizes = [10, 25, 50, 100];

  protected readonly lastPage = computed(
    () => Math.max(1, Math.ceil(this.page().totalItems / this.page().size)) - 1,
  );
  protected readonly firstItem = computed(() => this.page().page * this.page().size + 1);
  protected readonly lastItem = computed(() => this.firstItem() + this.page().items.length - 1);

  protected toggle(field: SortField): void {
    const reverse = this.sort().field === field && this.sort().direction === 'asc';
    this.sortChange.emit({ field, direction: reverse ? 'desc' : 'asc' });
  }

  protected ariaSort(field: SortField): 'ascending' | 'descending' | 'none' {
    if (this.sort().field !== field) {
      return 'none';
    }
    return this.sort().direction === 'asc' ? 'ascending' : 'descending';
  }
}
