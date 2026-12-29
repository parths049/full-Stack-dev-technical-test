import { DecimalPipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';

import { ImportResult } from '../inventory-api';

/** Enough to act on; thousands of rows would only slow the page down. */
const MAX_SHOWN_ISSUES = 200;

@Component({
  imports: [DecimalPipe],
  selector: 'app-import-report',
  styleUrl: './import-report.scss',
  template: `
    <section aria-labelledby="report-title">
      <div class="head">
        <div>
          <h2 id="report-title">
            Imported {{ result().importedRows | number }} of {{ result().totalRows | number }}
            {{ result().totalRows === 1 ? 'row' : 'rows' }} from {{ fileName() }}
          </h2>
          @if (skipped()) {
            <p>{{ skipped() }}</p>
          }
          @for (notice of result().notices; track notice) {
            <p>{{ notice }}</p>
          }
        </div>
        <button type="button" class="button" (click)="dismissed.emit()">Dismiss</button>
      </div>

      @if (result().issues.length > 0) {
        <div class="scroll" tabindex="0" role="region" aria-label="Rows that were not imported">
          <table role="table">
            <thead role="rowgroup">
              <tr role="row">
                <th scope="col" role="columnheader">Row</th>
                <th scope="col" role="columnheader">Column</th>
                <th scope="col" role="columnheader">Problem</th>
              </tr>
            </thead>
            <tbody role="rowgroup">
              @for (issue of shownIssues(); track $index) {
                <tr role="row">
                  <td role="cell">{{ issue.row }}</td>
                  <td role="cell">{{ issue.column ?? 'Duplicate' }}</td>
                  <td role="cell">{{ issue.message }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        @if (result().issues.length > shownIssues().length) {
          <p class="more">
            Showing the first {{ shownIssues().length }} of
            {{ result().issues.length | number }} problems.
          </p>
        }
      }
    </section>
  `,
})
export class ImportReport {
  readonly fileName = input.required<string>();
  readonly result = input.required<ImportResult>();
  readonly dismissed = output<void>();

  protected readonly shownIssues = computed(() => this.result().issues.slice(0, MAX_SHOWN_ISSUES));

  protected readonly skipped = computed(() => {
    const { duplicateRows, invalidRows } = this.result();
    const parts = [];
    if (duplicateRows > 0) {
      parts.push(`${duplicateRows} ${duplicateRows === 1 ? 'duplicate' : 'duplicates'}`);
    }
    if (invalidRows > 0) {
      parts.push(`${invalidRows} ${invalidRows === 1 ? 'row' : 'rows'} with invalid data`);
    }
    return parts.length > 0 ? `Skipped ${parts.join(' and ')}.` : '';
  });
}
