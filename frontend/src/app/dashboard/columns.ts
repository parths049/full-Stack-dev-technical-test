import { formatCurrency, formatDate, formatNumber } from '@angular/common';

import { ProductFilter, SortField, TextMatch } from '../inventory-api';

export interface Column {
  field: SortField;
  label: string;
  numeric?: boolean;
}

export const COLUMNS: Column[] = [
  { field: 'sku', label: 'Product SKU' },
  { field: 'name', label: 'Product Name' },
  { field: 'category', label: 'Category' },
  { field: 'purchaseDate', label: 'Purchase Date' },
  { field: 'unitPrice', label: 'Unit Price', numeric: true },
  { field: 'quantity', label: 'Quantity', numeric: true },
  { field: 'stockAgeDays', label: 'Stock Age (Days)', numeric: true },
];

export const TEXT_MATCHES: { value: TextMatch; label: string }[] = [
  { value: 'CONTAINS', label: 'contains' },
  { value: 'NOT_CONTAINS', label: 'does not contain' },
  { value: 'EQUALS', label: 'is' },
  { value: 'STARTS_WITH', label: 'starts with' },
  { value: 'ENDS_WITH', label: 'ends with' },
];

/** The conditions that belong to each column. */
const FILTER_KEYS: Record<SortField, (keyof ProductFilter)[]> = {
  sku: ['sku', 'skuMatch'],
  name: ['name', 'nameMatch'],
  category: ['category'],
  purchaseDate: ['purchasedFrom', 'purchasedTo'],
  unitPrice: ['minPrice', 'maxPrice'],
  quantity: ['minQuantity', 'maxQuantity'],
  stockAgeDays: ['minAge', 'maxAge'],
};

export function withoutColumn(filter: ProductFilter, field: SortField): ProductFilter {
  const rest = { ...filter };
  for (const key of FILTER_KEYS[field]) {
    delete rest[key];
  }
  return rest;
}

/** Drops empty conditions, so that a filter without conditions has no keys. */
export function clean(filter: ProductFilter): ProductFilter {
  const result: Record<string, unknown> = {};
  for (const [key, value] of Object.entries(filter)) {
    const text = typeof value === 'string' ? value.trim() : value;
    if (
      text !== undefined &&
      text !== null &&
      text !== '' &&
      !(Array.isArray(text) && !text.length)
    ) {
      result[key] = text;
    }
  }
  if (!result['sku']) {
    delete result['skuMatch'];
  }
  if (!result['name']) {
    delete result['nameMatch'];
  }
  return result as ProductFilter;
}

/** Describes the condition of a column for people, or returns null if it has none. */
export function describeFilter(filter: ProductFilter, field: SortField): string | null {
  switch (field) {
    case 'sku':
      return describeText('SKU', filter.sku, filter.skuMatch);
    case 'name':
      return describeText('Name', filter.name, filter.nameMatch);
    case 'category':
      return filter.category?.length ? `Category: ${filter.category.join(' or ')}` : null;
    case 'purchaseDate':
      return describeRange('Purchased', filter.purchasedFrom, filter.purchasedTo, (date) =>
        formatDate(date, 'd MMM yyyy', 'en-US'),
      );
    case 'unitPrice':
      return describeRange('Unit price', filter.minPrice, filter.maxPrice, (price) =>
        formatCurrency(price, 'en-US', '$'),
      );
    case 'quantity':
      return describeRange('Quantity', filter.minQuantity, filter.maxQuantity, number);
    case 'stockAgeDays': {
      const range = describeRange('Stock age', filter.minAge, filter.maxAge, number);
      return range && `${range} days`;
    }
  }
}

const number = (value: number) => formatNumber(value, 'en-US');

function describeText(label: string, text?: string, match: TextMatch = 'CONTAINS'): string | null {
  return text ? `${label} ${TEXT_MATCHES.find((m) => m.value === match)!.label} “${text}”` : null;
}

function describeRange<T>(
  label: string,
  from: T | undefined,
  to: T | undefined,
  format: (value: T) => string,
): string | null {
  if (from === undefined && to === undefined) {
    return null;
  }
  if (from === to) {
    return `${label}: ${format(from!)}`;
  }
  if (to === undefined) {
    return `${label}: from ${format(from!)}`;
  }
  return from === undefined
    ? `${label}: up to ${format(to)}`
    : `${label}: ${format(from)} to ${format(to)}`;
}
