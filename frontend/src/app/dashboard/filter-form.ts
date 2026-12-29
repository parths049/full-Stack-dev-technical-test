import { DecimalPipe } from '@angular/common';
import { Component, computed, input, linkedSignal, output, signal } from '@angular/core';

import { CategoryCount, ProductFilter, SortField } from '../inventory-api';
import { COLUMNS, TEXT_MATCHES, clean, withoutColumn } from './columns';

type RangeKey = 'minPrice' | 'maxPrice' | 'minQuantity' | 'maxQuantity' | 'minAge' | 'maxAge';

/** Edits the conditions of one or more columns. Nothing changes until they are applied. */
@Component({
  imports: [DecimalPipe],
  selector: 'app-filter-form',
  styleUrl: './filter-form.scss',
  templateUrl: './filter-form.html',
})
export class FilterForm {
  /** The columns to show. */
  readonly fields = input.required<SortField[]>();
  readonly filter = input.required<ProductFilter>();
  readonly categories = input.required<CategoryCount[]>();

  readonly applied = output<ProductFilter>();

  protected readonly draft = linkedSignal(() => this.filter());
  protected readonly categorySearch = signal('');

  protected readonly columns = computed(() =>
    COLUMNS.filter((c) => this.fields().includes(c.field)),
  );
  protected readonly shownCategories = computed(() => {
    const search = this.categorySearch().trim().toLowerCase();
    return this.categories().filter((c) => c.name.toLowerCase().includes(search));
  });

  protected readonly matches = TEXT_MATCHES;
  protected readonly ranges: Partial<
    Record<
      SortField,
      {
        min: RangeKey;
        max: RangeKey;
        step: string;
        presets: { label: string; min?: number; max?: number }[];
      }
    >
  > = {
    unitPrice: { min: 'minPrice', max: 'maxPrice', step: '0.01', presets: [] },
    quantity: {
      min: 'minQuantity',
      max: 'maxQuantity',
      step: '1',
      presets: [
        { label: 'Out of stock', max: 0 },
        { label: '10 or fewer', max: 10 },
        { label: '100 or more', min: 100 },
      ],
    },
    stockAgeDays: {
      min: 'minAge',
      max: 'maxAge',
      step: '1',
      presets: [
        { label: '0–30', min: 0, max: 30 },
        { label: '31–90', min: 31, max: 90 },
        { label: '91–180', min: 91, max: 180 },
        { label: '181–365', min: 181, max: 365 },
        { label: 'Over a year', min: 366 },
      ],
    },
  };
  protected readonly datePresets = [
    { label: 'Last 7 days', range: () => [daysAgo(6), daysAgo(0)] },
    { label: 'Last 30 days', range: () => [daysAgo(29), daysAgo(0)] },
    { label: 'Last 90 days', range: () => [daysAgo(89), daysAgo(0)] },
    { label: 'This year', range: () => yearRange(0) },
    { label: 'Last year', range: () => yearRange(-1) },
  ];

  /** The columns whose range starts after it ends, which would never match anything. */
  protected readonly reversed = computed(() => {
    const d = this.draft();
    const isReversed = <T extends string | number>(from?: T, to?: T) =>
      from !== undefined && to !== undefined && from > to;
    return {
      purchaseDate: isReversed(d.purchasedFrom, d.purchasedTo),
      unitPrice: isReversed(d.minPrice, d.maxPrice),
      quantity: isReversed(d.minQuantity, d.maxQuantity),
      stockAgeDays: isReversed(d.minAge, d.maxAge),
    } as Partial<Record<SortField, boolean>>;
  });

  protected set(change: ProductFilter): void {
    this.draft.update((draft) => ({ ...draft, ...change }));
  }

  protected setNumber(key: RangeKey, input: HTMLInputElement): void {
    this.set({ [key]: Number.isNaN(input.valueAsNumber) ? undefined : input.valueAsNumber });
  }

  protected setRange(minKey: RangeKey, maxKey: RangeKey, min?: number, max?: number): void {
    this.set({ [minKey]: min, [maxKey]: max });
  }

  protected toggleCategory(name: string, chosen: boolean): void {
    const others = (this.draft().category ?? []).filter((c) => c !== name);
    this.set({ category: chosen ? [...others, name].sort() : others });
  }

  protected setDates([purchasedFrom, purchasedTo]: string[]): void {
    this.set({ purchasedFrom, purchasedTo });
  }

  protected apply(event: Event): void {
    event.preventDefault();
    if (!Object.values(this.reversed()).includes(true)) {
      this.applied.emit(clean(this.draft()));
    }
  }

  protected clear(): void {
    this.applied.emit(clean(this.fields().reduce(withoutColumn, this.filter())));
    this.draft.set(this.filter());
  }
}

function daysAgo(days: number): string {
  const date = new Date();
  date.setDate(date.getDate() - days);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function yearRange(offset: number): string[] {
  const year = new Date().getFullYear() + offset;
  return [`${year}-01-01`, `${year}-12-31`];
}
