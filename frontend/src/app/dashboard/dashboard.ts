import { httpResource } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';

import {
  ImportResult,
  InventoryApi,
  InventorySummary,
  PRODUCTS_URL,
  ProductPage,
  Sort,
  describeError,
} from '../inventory-api';
import { ImportReport } from './import-report';
import { ProductTable } from './product-table';
import { SummaryCard } from './summary-card';

@Component({
  imports: [ImportReport, ProductTable, SummaryCard],
  selector: 'app-dashboard',
  styleUrl: './dashboard.scss',
  templateUrl: './dashboard.html',
})
export class Dashboard {
  private readonly api = inject(InventoryApi);

  protected readonly page = signal(0);
  protected readonly pageSize = signal(10);
  protected readonly sort = signal<Sort>({ field: 'purchaseDate', direction: 'desc' });

  protected readonly products = httpResource<ProductPage>(() => ({
    url: PRODUCTS_URL,
    params: {
      page: this.page(),
      size: this.pageSize(),
      sort: this.sort().field,
      direction: this.sort().direction,
    },
  }));
  protected readonly summary = httpResource<InventorySummary>(() => `${PRODUCTS_URL}/summary`);

  /** Keeps the last loaded page on screen while the next one loads. */
  protected readonly shownPage = linkedSignal<ProductPage | undefined, ProductPage | undefined>({
    source: () => (this.products.hasValue() ? this.products.value() : undefined),
    computation: (loaded, previous) => loaded ?? previous?.value,
  });
  protected readonly shownSummary = computed(() =>
    this.summary.hasValue() ? this.summary.value() : undefined,
  );
  protected readonly loadError = computed(() => {
    const error = this.products.error() ?? this.summary.error();
    return error ? describeError(error) : null;
  });

  protected readonly requiredColumns = [
    'Product SKU',
    'Product Name',
    'Category',
    'Purchase Date',
    'Unit Price',
    'Quantity',
  ];

  protected readonly importing = signal(false);
  protected readonly importError = signal<string | null>(null);
  protected readonly importReport = signal<{ fileName: string; result: ImportResult } | null>(null);

  protected sortBy(sort: Sort): void {
    this.sort.set(sort);
    this.page.set(0);
  }

  protected changePageSize(size: number): void {
    this.pageSize.set(size);
    this.page.set(0);
  }

  protected importFrom(input: HTMLInputElement): void {
    const file = input.files?.[0];
    // Without this, choosing the same file again after fixing it would not fire a change event.
    input.value = '';
    if (!file) {
      return;
    }
    this.importing.set(true);
    this.importError.set(null);
    this.importReport.set(null);
    this.api.importFile(file).subscribe({
      next: (result) => {
        this.importing.set(false);
        this.importReport.set({ fileName: file.name, result });
        this.page.set(0);
        this.reload();
      },
      error: (error: unknown) => {
        this.importing.set(false);
        this.importError.set(`${file.name} was not imported. ${describeError(error)}`);
      },
    });
  }

  protected reload(): void {
    this.products.reload();
    this.summary.reload();
  }
}
