import { DecimalPipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';

@Component({
  imports: [DecimalPipe],
  selector: 'app-paginator',
  styleUrl: './paginator.scss',
  template: `
    <p class="showing">
      Showing <strong>{{ first() | number }}</strong> to <strong>{{ last() | number }}</strong> of
      <strong>{{ totalItems() | number }}</strong> entries
    </p>
    <label>
      Rows per page
      <select #size class="select" (change)="pageSizeChange.emit(+size.value)">
        @for (option of pageSizes; track option) {
          <option [value]="option" [selected]="option === pageSize()">{{ option }}</option>
        }
      </select>
    </label>
    <p>Page {{ page() + 1 | number }} of {{ pageCount() | number }}</p>
    <nav aria-label="Table pages">
      <button type="button" aria-label="First page" [disabled]="page() === 0" (click)="go(0)">
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
          <path d="m11 7-5 5 5 5M18 7l-5 5 5 5" />
        </svg>
      </button>
      <button
        type="button"
        aria-label="Previous page"
        [disabled]="page() === 0"
        (click)="go(page() - 1)"
      >
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m14 7-5 5 5 5" /></svg>
      </button>
      @for (item of items(); track item) {
        @if (item < 0) {
          <span aria-hidden="true">…</span>
        } @else {
          <button
            type="button"
            class="number"
            [attr.aria-label]="'Page ' + (item + 1)"
            [attr.aria-current]="item === page() ? 'page' : null"
            (click)="go(item)"
          >
            {{ item + 1 }}
          </button>
        }
      }
      <button
        type="button"
        aria-label="Next page"
        [disabled]="page() >= pageCount() - 1"
        (click)="go(page() + 1)"
      >
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true"><path d="m10 7 5 5-5 5" /></svg>
      </button>
      <button
        type="button"
        aria-label="Last page"
        [disabled]="page() >= pageCount() - 1"
        (click)="go(pageCount() - 1)"
      >
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
          <path d="m6 7 5 5-5 5M13 7l5 5-5 5" />
        </svg>
      </button>
    </nav>
  `,
})
export class Paginator {
  /** Counted from 0. */
  readonly page = input.required<number>();
  readonly pageSize = input.required<number>();
  readonly totalItems = input.required<number>();

  readonly pageChange = output<number>();
  readonly pageSizeChange = output<number>();

  protected readonly pageSizes = [10, 25, 50, 100];

  protected readonly pageCount = computed(() =>
    Math.max(1, Math.ceil(this.totalItems() / this.pageSize())),
  );
  protected readonly first = computed(() =>
    Math.min(this.totalItems(), this.page() * this.pageSize() + 1),
  );
  protected readonly last = computed(() =>
    Math.min(this.totalItems(), (this.page() + 1) * this.pageSize()),
  );
  protected readonly items = computed(() => pageItems(this.page(), this.pageCount()));

  protected go(page: number): void {
    if (page !== this.page()) {
      this.pageChange.emit(page);
    }
  }
}

/** The page numbers to offer. A negative number stands for a gap. */
export function pageItems(page: number, count: number): number[] {
  const range = (from: number, to: number) => Array.from({ length: to - from }, (_, i) => from + i);
  if (count <= 7) {
    return range(0, count);
  }
  if (page < 4) {
    return [...range(0, 5), -1, count - 1];
  }
  if (page >= count - 4) {
    return [0, -1, ...range(count - 5, count)];
  }
  return [0, -1, page - 1, page, page + 1, -2, count - 1];
}
