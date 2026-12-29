import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, input } from '@angular/core';

import { InventorySummary } from '../inventory-api';
import { AgeBar } from './age-bar';

@Component({
  imports: [AgeBar, CurrencyPipe, DecimalPipe],
  selector: 'app-summary-card',
  styleUrl: './summary-card.scss',
  template: `
    <dl>
      <div class="card value">
        <dt>
          <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
            <path
              d="M3 8a2 2 0 0 1 2-2h13v3M3 8v9a3 3 0 0 0 3 3h13a2 2 0 0 0 2-2v-7a2 2 0 0 0-2-2H4M16.5 14.5h.01"
            />
          </svg>
          Total inventory value
        </dt>
        <dd class="figure">{{ summary() ? (summary()!.totalValue | currency) : '–' }}</dd>
        <dd class="note">Unit price × quantity</dd>
      </div>
      <div class="card">
        <dt>
          <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="m12 3 8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9" />
          </svg>
          Total products
        </dt>
        <dd class="figure">{{ summary() ? (summary()!.totalProducts | number) : '–' }}</dd>
        @if (summary(); as s) {
          <dd class="note">
            In {{ s.totalEntries | number }} stock {{ s.totalEntries === 1 ? 'entry' : 'entries' }}
          </dd>
        }
      </div>
      <div class="card">
        <dt>
          <svg class="icon" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M12 7v5l3 2M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0" />
          </svg>
          Average stock age
        </dt>
        <dd class="figure">
          {{ summary() ? (summary()!.averageStockAgeDays | number: '1.0-1') : '–' }}
          @if (summary()) {
            <span>days</span>
          }
        </dd>
        @if (summary(); as s) {
          @if (s.oldestStockAgeDays > 0) {
            <!-- Also the key for the bars in the table. -->
            <dd class="note scale">
              <app-age-bar
                [age]="s.oldestStockAgeDays"
                [average]="s.averageStockAgeDays"
                [oldest]="s.oldestStockAgeDays"
              />
              <span>Up to average</span>
              <span>Older, up to {{ s.oldestStockAgeDays | number }} days</span>
            </dd>
          }
        }
      </div>
    </dl>
  `,
})
export class SummaryCard {
  readonly summary = input.required<InventorySummary | undefined>();
}
