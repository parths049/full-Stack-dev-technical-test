import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ImportResult, InventorySummary, Product, ProductPage } from '../inventory-api';
import { Dashboard } from './dashboard';

const lamp: Product = {
  id: 1,
  sku: 'A-1',
  name: 'Lamp',
  category: 'Home',
  purchaseDate: '2024-03-25',
  unitPrice: 19.5,
  quantity: 4,
  stockAgeDays: 50,
};
const summary: InventorySummary = {
  totalProducts: 11,
  totalEntries: 12,
  totalValue: 1234.5,
  averageStockAgeDays: 45.5,
  oldestStockAgeDays: 100,
};

describe('Dashboard', () => {
  let fixture: ComponentFixture<Dashboard>;
  let http: HttpTestingController;
  let element: HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [Dashboard],
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Dashboard);
    element = fixture.nativeElement;
    TestBed.tick();
  });

  afterEach(() => http.verify());

  async function answer(params: Record<string, string>, page: Partial<ProductPage> = {}) {
    TestBed.tick();
    const request = http.expectOne((r) => r.url === '/api/products');
    for (const [name, value] of Object.entries(params)) {
      expect(request.request.params.get(name)).toBe(value);
    }
    request.flush({ items: [lamp], page: 0, size: 10, totalItems: 12, ...page });
    await fixture.whenStable();
  }

  /** Call before `answer`, which waits until no request is left open. */
  function answerSummary() {
    TestBed.tick();
    http.expectOne('/api/products/summary').flush(summary);
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll('button')].find((b) => b.textContent!.trim() === label)!;
  }

  function chooseFile() {
    const input = element.querySelector<HTMLInputElement>('input[type=file]')!;
    const file = new File(['x'], 'stock.xlsx');
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
  }

  it('shows the summary and the products', async () => {
    answerSummary();
    await answer({ page: '0', size: '10', sort: 'purchaseDate', direction: 'desc' });

    const card = element.querySelector('app-summary-card')!.textContent!;
    expect(card).toContain('11');
    expect(card).toContain('$1,234.50');
    expect(card).toContain('45.5');
    const cells = [...element.querySelectorAll('tbody td')].map((td) => td.textContent!.trim());
    expect(cells).toEqual(['A-1', 'Lamp', 'Home', '25 Mar 2024', '$19.50', '4', '50']);
    expect(element.querySelector('nav')!.textContent).toContain('1–1 of 12');
  });

  it('sorts and pages on the server', async () => {
    answerSummary();
    await answer({});

    button('Next').click();
    await answer({ page: '1' }, { page: 1 });
    expect(button('Next').disabled).toBe(true);

    button('Quantity').click();
    await answer({ page: '0', sort: 'quantity', direction: 'asc' });
    button('Quantity').click();
    await answer({ sort: 'quantity', direction: 'desc' });
    expect(button('Quantity').closest('th')!.getAttribute('aria-sort')).toBe('descending');

    // The sort control that replaces the column headers on small screens.
    const field = element.querySelector<HTMLSelectElement>('.compact-sort select')!;
    field.value = 'name';
    field.dispatchEvent(new Event('change'));
    await answer({ page: '0', sort: 'name', direction: 'desc' });
    element.querySelector<HTMLButtonElement>('.compact-sort button')!.click();
    await answer({ sort: 'name', direction: 'asc' });
  });

  it('imports a file, reports the skipped rows and reloads', async () => {
    answerSummary();
    await answer({});

    chooseFile();
    const request = http.expectOne('/api/products/import');
    expect((request.request.body as FormData).get('file')).toBeInstanceOf(File);
    const result: ImportResult = {
      totalRows: 3,
      importedRows: 1,
      duplicateRows: 1,
      invalidRows: 1,
      issues: [
        { row: 3, column: 'Quantity', type: 'INVALID', message: 'The cell is empty.' },
        { row: 4, column: null, type: 'DUPLICATE', message: 'Same as row 2.' },
      ],
      notices: [],
    };
    request.flush(result);
    answerSummary();
    await answer({ page: '0' });

    const report = element.querySelector('app-import-report')!.textContent!;
    expect(report).toContain('Imported 1 of 3');
    expect(report).toContain('Skipped 1 duplicate and 1 row with invalid data.');
    expect(report).toContain('Same as row 2.');
  });

  it('shows why a file was rejected', async () => {
    answerSummary();
    await answer({});

    chooseFile();
    http
      .expectOne('/api/products/import')
      .flush(
        { detail: 'The file is empty.' },
        { status: 422, statusText: 'Unprocessable Content' },
      );
    await fixture.whenStable();

    expect(element.querySelector('.alert')!.textContent).toContain(
      'stock.xlsx was not imported. The file is empty.',
    );
  });

  it('explains an empty inventory', async () => {
    answerSummary();
    await answer({}, { items: [], totalItems: 0 });

    expect(element.querySelector('.empty')!.textContent).toContain('No products yet');
  });
});
