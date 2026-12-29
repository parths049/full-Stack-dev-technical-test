import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export const PRODUCTS_URL = '/api/products';

export interface Product {
  id: number;
  sku: string;
  name: string;
  category: string;
  /** ISO date, for example 2024-03-25. */
  purchaseDate: string;
  unitPrice: number;
  quantity: number;
  stockAgeDays: number;
  /** Increases with every edit. */
  version: number;
}

export interface ProductPage {
  items: Product[];
  page: number;
  size: number;
  totalItems: number;
}

export interface InventorySummary {
  /** Distinct SKUs. */
  totalProducts: number;
  /** Stored rows; one SKU has one per purchase date. */
  totalEntries: number;
  totalValue: number;
  averageStockAgeDays: number;
  oldestStockAgeDays: number;
}

export interface RowIssue {
  row: number;
  column: string | null;
  type: 'INVALID' | 'DUPLICATE';
  message: string;
}

export interface ImportResult {
  totalRows: number;
  importedRows: number;
  duplicateRows: number;
  invalidRows: number;
  issues: RowIssue[];
  notices: string[];
}

export interface CategoryCount {
  name: string;
  entries: number;
}

export type TextMatch = 'CONTAINS' | 'NOT_CONTAINS' | 'EQUALS' | 'STARTS_WITH' | 'ENDS_WITH';

/** An entry has to meet every condition that is set. Both ends of a range are included. */
export interface ProductFilter {
  search?: string;
  sku?: string;
  skuMatch?: TextMatch;
  name?: string;
  nameMatch?: TextMatch;
  category?: string[];
  /** ISO dates. */
  purchasedFrom?: string;
  purchasedTo?: string;
  minPrice?: number;
  maxPrice?: number;
  minQuantity?: number;
  maxQuantity?: number;
  minAge?: number;
  maxAge?: number;
}

export type ProductUpdate = Omit<Product, 'id' | 'stockAgeDays'>;

export type SortField = Exclude<keyof Product, 'id' | 'version'>;

export interface Sort {
  field: SortField;
  direction: 'asc' | 'desc';
}

@Injectable({ providedIn: 'root' })
export class InventoryApi {
  private readonly http = inject(HttpClient);

  importFile(file: File): Observable<ImportResult> {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<ImportResult>(`${PRODUCTS_URL}/import`, body);
  }

  update(id: number, values: ProductUpdate): Observable<Product> {
    return this.http.put<Product>(`${PRODUCTS_URL}/${id}`, values);
  }

  /** Deletes the given entries, or everything that matches a filter. */
  delete(target: { ids: number[] } | { filter: ProductFilter }): Observable<{ deleted: number }> {
    return this.http.post<{ deleted: number }>(`${PRODUCTS_URL}/delete`, target);
  }
}

/** The server explains its errors in the `detail` of a problem details body. */
export function describeError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (typeof error.error?.detail === 'string') {
      return error.error.detail;
    }
    if (error.status === 413) {
      return 'The file is larger than 10 MB.';
    }
  }
  return 'The server cannot be reached. Check that it is running and try again.';
}
