import {
  Component,
  DestroyRef,
  ElementRef,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';

import { CategoryCount, ProductFilter, SortField } from '../inventory-api';
import { COLUMNS, clean, describeFilter, withoutColumn } from './columns';
import { FilterForm } from './filter-form';

/** The search box, the panel with the filters of every column, and the active filters. */
@Component({
  imports: [FilterForm],
  selector: 'app-filter-bar',
  styleUrl: './filter-bar.scss',
  template: `
    <div class="controls">
      <div class="search">
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M11 18a7 7 0 1 0 0-14 7 7 0 0 0 0 14M16 16l4.5 4.5" />
        </svg>
        <input
          #search
          type="search"
          class="field"
          maxlength="200"
          placeholder="Search SKU, name or category"
          aria-label="Search products"
          (input)="searchSoon(search.value)"
        />
      </div>
      <button type="button" class="button" (click)="panelOpen.set(true); panel.showModal()">
        <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
          <path d="M4 6h16M7 12h10M10 18h4" />
        </svg>
        Filters
        @if (active().length) {
          <span class="count">{{ active().length }}</span>
        }
      </button>
    </div>

    @if (active().length) {
      <ul aria-label="Active filters">
        @for (condition of active(); track condition.field) {
          <li>
            <span>{{ condition.text }}</span>
            <button
              type="button"
              [attr.aria-label]="'Remove filter ' + condition.text"
              (click)="remove(condition.field)"
            >
              <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
                <path d="M7 7l10 10M17 7 7 17" />
              </svg>
            </button>
          </li>
        }
        <li class="clear">
          <button type="button" (click)="clearAll()">Clear all</button>
        </li>
      </ul>
    }

    <dialog
      #panel
      class="panel"
      aria-labelledby="filters-title"
      (click)="closeOnBackdrop($event)"
      (close)="panelOpen.set(false)"
    >
      <div class="panel-head">
        <h2 id="filters-title">Filters</h2>
        <button type="button" class="button" (click)="panel.close()">Close</button>
      </div>
      <!-- Created again each time, so it never shows values that were not applied. -->
      @if (panelOpen()) {
        <app-filter-form
          [fields]="allFields"
          [filter]="filter()"
          [categories]="categories()"
          (applied)="filterChange.emit($event); panel.close()"
        />
      }
    </dialog>
  `,
})
export class FilterBar {
  readonly filter = input.required<ProductFilter>();
  readonly categories = input.required<CategoryCount[]>();

  readonly filterChange = output<ProductFilter>();

  private readonly panel = viewChild.required<ElementRef<HTMLDialogElement>>('panel');
  private readonly searchInput = viewChild.required<ElementRef<HTMLInputElement>>('search');
  private searchTimer?: ReturnType<typeof setTimeout>;

  protected readonly panelOpen = signal(false);
  protected readonly allFields = COLUMNS.map((column) => column.field);
  protected readonly active = computed(() =>
    this.allFields
      .map((field) => ({ field, text: describeFilter(this.filter(), field) }))
      .filter((condition) => condition.text !== null),
  );

  constructor() {
    // Follows a search that is cleared elsewhere, but never changes what someone is typing.
    effect(() => {
      const search = this.filter().search ?? '';
      const input = this.searchInput().nativeElement;
      if (this.searchTimer === undefined && input.value.trim() !== search) {
        input.value = search;
      }
    });
    inject(DestroyRef).onDestroy(() => clearTimeout(this.searchTimer));
  }

  /** Waits for a pause in the typing, so not every letter sends a request. */
  protected searchSoon(search: string): void {
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => {
      this.searchTimer = undefined;
      this.filterChange.emit(clean({ ...this.filter(), search }));
    }, 300);
  }

  protected remove(field: SortField): void {
    this.filterChange.emit(withoutColumn(this.filter(), field));
  }

  /** Keeps the search, which has its own control. */
  protected clearAll(): void {
    this.filterChange.emit(clean({ search: this.filter().search }));
  }

  protected closeOnBackdrop(event: Event): void {
    if (event.target === this.panel().nativeElement) {
      this.panel().nativeElement.close();
    }
  }
}
