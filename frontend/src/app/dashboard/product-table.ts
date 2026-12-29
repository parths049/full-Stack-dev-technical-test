import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import {
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';

import {
  CategoryCount,
  Product,
  ProductFilter,
  ProductPage,
  Sort,
  SortField,
} from '../inventory-api';
import { AgeBar } from './age-bar';
import { COLUMNS, describeFilter } from './columns';
import { DeleteRequest } from './delete-dialog';
import { FilterBar } from './filter-bar';
import { FilterForm } from './filter-form';
import { Paginator } from './paginator';

/** Either single entries, also from other pages, or everything that matches the filter. */
type Selection = ReadonlySet<number> | 'all';

const NOTHING: Selection = new Set<number>();

@Component({
  imports: [AgeBar, CurrencyPipe, DatePipe, DecimalPipe, FilterBar, FilterForm, Paginator],
  selector: 'app-product-table',
  styleUrl: './product-table.scss',
  templateUrl: './product-table.html',
})
export class ProductTable {
  readonly page = input.required<ProductPage>();
  readonly sort = input.required<Sort>();
  readonly filter = input.required<ProductFilter>();
  readonly categories = input.required<CategoryCount[]>();
  /** Ages over the whole inventory, not only this page, so the bars compare across pages. */
  readonly averageAge = input.required<number>();
  readonly oldestAge = input.required<number>();
  readonly loading = input(false);

  readonly sortChange = output<Sort>();
  readonly filterChange = output<ProductFilter>();
  readonly pageChange = output<number>();
  readonly pageSizeChange = output<number>();
  readonly editRequested = output<Product>();
  readonly deleteRequested = output<DeleteRequest>();

  protected readonly columns = COLUMNS;

  private readonly injector = inject(Injector);
  protected readonly columnFilter = signal<SortField | null>(null);
  private readonly popover = viewChild.required<ElementRef<HTMLElement>>('popover');

  private readonly matching = computed(
    () => ({ filter: this.filter(), total: this.page().totalItems }),
    { equal: (a, b) => a.filter === b.filter && a.total === b.total },
  );
  /** Starts again when other entries match, so nobody deletes entries that are out of sight. */
  protected readonly selection = linkedSignal<unknown, Selection>({
    source: this.matching,
    computation: () => NOTHING,
  });
  protected readonly selectedCount = computed(() => {
    const selection = this.selection();
    return selection === 'all' ? this.page().totalItems : selection.size;
  });
  protected readonly selectedOnPage = computed(
    () => this.page().items.filter((product) => this.isSelected(product)).length,
  );

  protected toggleSort(field: SortField): void {
    const reverse = this.sort().field === field && this.sort().direction === 'asc';
    this.sortChange.emit({ field, direction: reverse ? 'desc' : 'asc' });
  }

  protected ariaSort(field: SortField): 'ascending' | 'descending' | 'none' {
    if (this.sort().field !== field) {
      return 'none';
    }
    return this.sort().direction === 'asc' ? 'ascending' : 'descending';
  }

  protected isFiltered(field: SortField): boolean {
    return describeFilter(this.filter(), field) !== null;
  }

  protected openColumnFilter(field: SortField, button: HTMLElement): void {
    this.columnFilter.set(field);
    // Once its content is there.
    afterNextRender(
      () => {
        const popover = this.popover().nativeElement;
        popover.showPopover();
        const anchor = button.getBoundingClientRect();
        const rightmost = document.documentElement.clientWidth - popover.offsetWidth - 8;
        popover.style.left = `${Math.max(8, Math.min(anchor.left, rightmost)) + scrollX}px`;
        popover.style.top = `${anchor.bottom + 6 + scrollY}px`;
        popover.querySelector<HTMLElement>('input, select')?.focus({ preventScroll: true });
      },
      { injector: this.injector },
    );
  }

  /** The next time it opens, it must not show values that were not applied. */
  protected forgetColumnFilter(event: ToggleEvent): void {
    if (event.newState === 'closed') {
      this.columnFilter.set(null);
    }
  }

  protected applyColumnFilter(filter: ProductFilter): void {
    this.popover().nativeElement.hidePopover();
    this.filterChange.emit(filter);
  }

  protected isSelected(product: Product): boolean {
    const selection = this.selection();
    return selection === 'all' || selection.has(product.id);
  }

  protected select(products: Product[], selected: boolean): void {
    const previous = this.selection();
    // Taking an entry out of "all" leaves the rest of this page, because the other pages are not loaded.
    const ids = new Set(previous === 'all' ? this.page().items.map((p) => p.id) : previous);
    for (const product of products) {
      if (selected) {
        ids.add(product.id);
      } else {
        ids.delete(product.id);
      }
    }
    this.selection.set(ids);
  }

  protected clearSelection(): void {
    this.selection.set(NOTHING);
  }

  protected deleteSelected(): void {
    const selection = this.selection();
    this.deleteRequested.emit({
      target: selection === 'all' ? { filter: this.filter() } : { ids: [...selection] },
      count: this.selectedCount(),
    });
  }

  protected deleteOne(product: Product): void {
    this.deleteRequested.emit({ target: { ids: [product.id] }, count: 1, product });
  }
}
