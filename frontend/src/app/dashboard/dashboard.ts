import { httpResource } from '@angular/common/http';
import { Component, computed, effect, inject, linkedSignal, signal } from '@angular/core';

import {
  CategoryCount,
  ImportResult,
  InventoryApi,
  InventorySummary,
  PRODUCTS_URL,
  Product,
  ProductFilter,
  ProductPage,
  Sort,
  describeError,
} from '../inventory-api';
import { DeleteDialog, DeleteRequest } from './delete-dialog';
import { EditDialog } from './edit-dialog';
import { ImportReport } from './import-report';
import { ProductTable } from './product-table';
import { SummaryCard } from './summary-card';

@Component({
  imports: [DeleteDialog, EditDialog, ImportReport, ProductTable, SummaryCard],
  selector: 'app-dashboard',
  styleUrl: './dashboard.scss',
  templateUrl: './dashboard.html',
})
export class Dashboard {
  private readonly api = inject(InventoryApi);

  protected readonly page = signal(0);
  protected readonly pageSize = signal(25);
  protected readonly filter = signal<ProductFilter>({});
  protected readonly sort = signal<Sort>({ field: 'purchaseDate', direction: 'desc' });

  protected readonly products = httpResource<ProductPage>(() => ({
    url: PRODUCTS_URL,
    params: {
      ...this.filter(),
      page: this.page(),
      size: this.pageSize(),
      sort: this.sort().field,
      direction: this.sort().direction,
    },
  }));
  protected readonly summary = httpResource<InventorySummary>(() => `${PRODUCTS_URL}/summary`);
  private readonly categories = httpResource<CategoryCount[]>(() => `${PRODUCTS_URL}/categories`);

  /** Keeps the last loaded page on screen while the next one loads. */
  protected readonly shownPage = linkedSignal<ProductPage | undefined, ProductPage | undefined>({
    source: () => (this.products.hasValue() ? this.products.value() : undefined),
    computation: (loaded, previous) => loaded ?? previous?.value,
  });
  protected readonly shownSummary = computed(() =>
    this.summary.hasValue() ? this.summary.value() : undefined,
  );
  /** Without them only the category filter is empty, so a failure is not reported. */
  protected readonly shownCategories = computed(() =>
    this.categories.hasValue() ? this.categories.value() : [],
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

  protected readonly editing = signal<Product | null>(null);
  protected readonly deleting = signal<DeleteRequest | null>(null);
  protected readonly notice = signal<string | null>(null);

  constructor() {
    // Deleting can leave the current page behind the last one.
    effect(() => {
      const shown = this.shownPage();
      if (shown && shown.items.length === 0 && shown.totalItems > 0) {
        this.page.set(Math.ceil(shown.totalItems / shown.size) - 1);
      }
    });
  }

  protected filterBy(filter: ProductFilter): void {
    this.filter.set(filter);
    this.page.set(0);
  }

  protected showSaved(product: Product): void {
    this.editing.set(null);
    this.notice.set(`Changes to ${product.name} (${product.sku}) saved.`);
    this.reload();
  }

  protected showDeleted(count: number): void {
    this.deleting.set(null);
    this.notice.set(
      `${count.toLocaleString('en-US')} ${count === 1 ? 'entry' : 'entries'} deleted.`,
    );
    this.reload();
  }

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
    this.notice.set(null);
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
    this.categories.reload();
  }
}
