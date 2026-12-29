import { Component, computed, input } from '@angular/core';

/** An age drawn against the oldest stock: green up to the average age, amber for the days beyond it. */
@Component({
  selector: 'app-age-bar',
  host: { 'aria-hidden': 'true' },
  template: `
    <span class="within" [style.inline-size.%]="within()"></span>
    <span class="beyond" [style.inline-size.%]="beyond()"></span>
  `,
  styles: `
    :host {
      display: flex;
      height: 0.5rem;
      overflow: hidden;
      border-radius: 99px;
      background: var(--line);
    }

    .within {
      background: var(--brand);
    }

    .beyond {
      background: var(--amber);
    }
  `,
})
export class AgeBar {
  readonly age = input.required<number>();
  readonly average = input.required<number>();
  readonly oldest = input.required<number>();

  protected readonly within = computed(() => this.share(Math.min(this.age(), this.average())));
  protected readonly beyond = computed(() => this.share(Math.max(0, this.age() - this.average())));

  private share(days: number): number {
    return this.oldest() > 0 ? Math.min(100, (days / this.oldest()) * 100) : 0;
  }
}
