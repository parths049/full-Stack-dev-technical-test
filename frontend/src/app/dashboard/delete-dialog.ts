import { DecimalPipe } from '@angular/common';
import {
  Component,
  ElementRef,
  afterNextRender,
  inject,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';

import { InventoryApi, Product, ProductFilter, describeError } from '../inventory-api';

export interface DeleteRequest {
  target: { ids: number[] } | { filter: ProductFilter };
  count: number;
  /** Set when a single entry was chosen by its own button. */
  product?: Product;
}

/** Asks before deleting. Opens by itself. Remove it from the page when it is closed. */
@Component({
  imports: [DecimalPipe],
  selector: 'app-delete-dialog',
  styleUrl: './dialog.scss',
  template: `
    <dialog #dialog role="alertdialog" aria-labelledby="delete-title" (close)="closed.emit()">
      <h2 id="delete-title">
        Delete {{ request().count | number }} {{ request().count === 1 ? 'entry' : 'entries' }}?
      </h2>
      <p>
        @if (request().product; as product) {
          {{ product.name }} ({{ product.sku }}) will be removed from the inventory.
        } @else if (wholeInventory()) {
          This empties the whole inventory.
        } @else {
          They will be removed from the inventory.
        }
        This cannot be undone.
      </p>
      @if (error(); as message) {
        <p class="problem" role="alert">{{ message }}</p>
      }
      <div class="actions">
        <button type="button" class="button" (click)="dialog.close()">Cancel</button>
        <button type="button" class="button danger" [disabled]="deleting()" (click)="confirm()">
          {{ deleting() ? 'Deleting…' : 'Delete' }}
        </button>
      </div>
    </dialog>
  `,
})
export class DeleteDialog {
  readonly request = input.required<DeleteRequest>();

  readonly deleted = output<number>();
  readonly closed = output<void>();

  private readonly api = inject(InventoryApi);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  protected readonly deleting = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }

  protected wholeInventory(): boolean {
    const target = this.request().target;
    return 'filter' in target && Object.keys(target.filter).length === 0;
  }

  protected confirm(): void {
    this.deleting.set(true);
    this.error.set(null);
    this.api.delete(this.request().target).subscribe({
      next: ({ deleted }) => this.deleted.emit(deleted),
      error: (error: unknown) => {
        this.deleting.set(false);
        this.error.set(describeError(error));
      },
    });
  }
}
