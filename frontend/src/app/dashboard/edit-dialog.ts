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

import { CategoryCount, InventoryApi, Product, describeError } from '../inventory-api';

/** Opens by itself. Remove it from the page when it is closed. */
@Component({
  selector: 'app-edit-dialog',
  styleUrl: './dialog.scss',
  template: `
    <dialog #dialog aria-labelledby="edit-title" (close)="closed.emit()">
      <form #form (submit)="save($event, form)">
        <h2 id="edit-title">Edit entry</h2>
        <div class="grid">
          <label>
            Product SKU
            <input
              class="field"
              name="sku"
              required
              maxlength="64"
              pattern=".*\\S.*"
              [value]="product().sku"
            />
          </label>
          <label>
            Category
            <input
              class="field"
              name="category"
              required
              maxlength="255"
              pattern=".*\\S.*"
              list="known-categories"
              [value]="product().category"
            />
            <datalist id="known-categories">
              @for (category of categories(); track category.name) {
                <option [value]="category.name"></option>
              }
            </datalist>
          </label>
          <label class="wide">
            Product Name
            <input
              class="field"
              name="name"
              required
              maxlength="255"
              pattern=".*\\S.*"
              [value]="product().name"
            />
          </label>
          <label class="wide">
            Purchase Date
            <input
              class="field"
              name="purchaseDate"
              type="date"
              required
              [value]="product().purchaseDate"
            />
          </label>
          <label>
            Unit Price (USD)
            <input
              class="field"
              name="unitPrice"
              type="number"
              required
              min="0"
              max="9999999999.99"
              step="0.01"
              [value]="product().unitPrice"
            />
          </label>
          <label>
            Quantity
            <input
              class="field"
              name="quantity"
              type="number"
              required
              min="0"
              max="2147483647"
              step="1"
              [value]="product().quantity"
            />
          </label>
        </div>
        @if (error(); as message) {
          <p class="problem" role="alert">{{ message }}</p>
        }
        <div class="actions">
          <button type="button" class="button" (click)="dialog.close()">Cancel</button>
          <button type="submit" class="button primary" [disabled]="saving()">
            {{ saving() ? 'Saving…' : 'Save changes' }}
          </button>
        </div>
      </form>
    </dialog>
  `,
})
export class EditDialog {
  readonly product = input.required<Product>();
  readonly categories = input.required<CategoryCount[]>();

  readonly saved = output<Product>();
  readonly closed = output<void>();

  private readonly api = inject(InventoryApi);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }

  protected save(event: Event, form: HTMLFormElement): void {
    event.preventDefault();
    const values = new FormData(form);
    const text = (name: string) => String(values.get(name)).trim();
    this.saving.set(true);
    this.error.set(null);
    this.api
      .update(this.product().id, {
        sku: text('sku'),
        name: text('name'),
        category: text('category'),
        purchaseDate: text('purchaseDate'),
        unitPrice: Number(text('unitPrice')),
        quantity: Number(text('quantity')),
        version: this.product().version,
      })
      .subscribe({
        next: (product) => this.saved.emit(product),
        error: (error: unknown) => {
          this.saving.set(false);
          this.error.set(describeError(error));
        },
      });
  }
}
