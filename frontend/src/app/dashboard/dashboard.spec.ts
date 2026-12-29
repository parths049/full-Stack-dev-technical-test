import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ImportResult, InventorySummary, Product, ProductPage } from '../inventory-api';
import { Dashboard } from './dashboard';
import { pageItems } from './paginator';

const lamp: Product = {
  id: 1,
  sku: 'A-1',
  name: 'Lamp',
  category: 'Home',
  purchaseDate: '2024-03-25',
  unitPrice: 19.5,
  quantity: 4,
  stockAgeDays: 50,
  version: 0,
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

  // jsdom has neither modal dialogs nor popovers.
  beforeAll(() => {
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
    HTMLDialogElement.prototype.close = function () {
      this.open = false;
      this.dispatchEvent(new Event('close'));
    };
    HTMLElement.prototype.showPopover = () => {};
    HTMLElement.prototype.hidePopover = () => {};
  });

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
    request.flush({ items: [lamp], page: 0, size: 25, totalItems: 30, ...page });
    await fixture.whenStable();
    return request.request.params;
  }

  /** Call before `answer`, which waits until no request is left open. */
  function answerSummary(change: Partial<InventorySummary> = {}) {
    TestBed.tick();
    http.expectOne('/api/products/summary').flush({ ...summary, ...change });
    http.expectOne('/api/products/categories').flush([
      { name: 'Home', entries: 20 },
      { name: 'Office', entries: 10 },
    ]);
  }

  function button(label: string): HTMLButtonElement {
    return [...element.querySelectorAll('button')].find(
      (b) => (b.getAttribute('aria-label') ?? b.textContent!.trim()) === label,
    )!;
  }

  function type(selector: string, value: string) {
    const input = element.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function tick(selector: string) {
    element.querySelector<HTMLInputElement>(selector)!.click();
    TestBed.tick();
  }

  function submit(selector: string) {
    element.querySelector(selector)!.dispatchEvent(new Event('submit', { cancelable: true }));
  }

  function chooseFile() {
    const input = element.querySelector<HTMLInputElement>('input[type=file]')!;
    const file = new File(['x'], 'stock.xlsx');
    Object.defineProperty(input, 'files', { value: [file], configurable: true });
    input.dispatchEvent(new Event('change'));
  }

  it('shows the summary and the products', async () => {
    answerSummary();
    await answer({ page: '0', size: '25', sort: 'purchaseDate', direction: 'desc' });

    const card = element.querySelector('app-summary-card')!.textContent!;
    expect(card).toContain('11');
    expect(card).toContain('$1,234.50');
    expect(card).toContain('45.5');
    const cells = [...element.querySelectorAll('tbody td')].map((td) => td.textContent!.trim());
    expect(cells).toEqual(['', 'A-1', 'Lamp', 'Home', '25 Mar 2024', '$19.50', '4', '50', '']);
    const paginator = element.querySelector('app-paginator')!.textContent!.replace(/\s+/g, ' ');
    expect(paginator).toContain('Showing 1 to 25 of 30 entries');
    expect(paginator).toContain('Page 1 of 2');
  });

  it('sorts and pages on the server', async () => {
    answerSummary();
    await answer({});

    button('Next page').click();
    await answer({ page: '1' }, { page: 1 });
    expect(button('Next page').disabled).toBe(true);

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

  it('tells an empty inventory from a filter without matches', async () => {
    answerSummary();
    await answer({}, { items: [], totalItems: 0 });
    expect(element.querySelector('.empty')).toBeNull();
    expect(element.querySelector('.no-match')).not.toBeNull();
    fixture.destroy();

    fixture = TestBed.createComponent(Dashboard);
    element = fixture.nativeElement;
    answerSummary({ totalEntries: 0 });
    await answer({}, { items: [], totalItems: 0 });
    expect(element.querySelector('.empty')!.textContent).toContain('No products yet');
  });

  it('searches after a pause in the typing', async () => {
    answerSummary();
    await answer({});

    type('app-filter-bar .search input', 'la');
    type('app-filter-bar .search input', 'lamp ');
    http.expectNone((r) => r.url === '/api/products');
    await new Promise((resolve) => setTimeout(resolve, 350));
    await answer({ search: 'lamp', page: '0' });
    expect(element.querySelector<HTMLInputElement>('.search input')!.value).toBe('lamp ');
  });

  it('filters by a column and removes the filter again', async () => {
    answerSummary();
    await answer({});

    button('Filter by Category').click();
    TestBed.tick();
    tick('.column-filter .options input');
    submit('.column-filter form');
    let params = await answer({ page: '0' });
    expect(params.getAll('category')).toEqual(['Home']);
    expect(button('Filter by Category (active)')).toBeDefined();

    button('Filter by Stock Age (Days)').click();
    TestBed.tick();
    type('.column-filter input[type=number]', '30');
    submit('.column-filter form');
    params = await answer({ minAge: '30' });
    expect(params.has('maxAge')).toBe(false);

    button('Remove filter Category: Home').click();
    params = await answer({ minAge: '30' });
    expect(params.has('category')).toBe(false);
  });

  it('does not apply a range that ends before it starts', async () => {
    answerSummary();
    await answer({});

    button('Filter by Unit Price').click();
    TestBed.tick();
    type('.column-filter label:first-child input', '20');
    type('.column-filter label:last-child input', '10');
    submit('.column-filter form');
    TestBed.tick();
    expect(element.querySelector('.column-filter .problem')).not.toBeNull();
  });

  it('edits an entry and shows why it could not be saved', async () => {
    answerSummary();
    await answer({});

    button('Edit Lamp, A-1').click();
    await fixture.whenStable();
    type('app-edit-dialog input[name=name]', ' Desk lamp ');
    type('app-edit-dialog input[name=unitPrice]', '20.25');
    submit('app-edit-dialog form');
    const expected = { sku: 'A-1', name: 'Desk lamp', unitPrice: 20.25, quantity: 4, version: 0 };
    const refused = http.expectOne({ method: 'PUT', url: '/api/products/1' });
    expect(refused.request.body).toMatchObject(expected);
    refused.flush({ detail: 'Someone else.' }, { status: 409, statusText: 'Conflict' });
    await fixture.whenStable();
    expect(element.querySelector('app-edit-dialog .problem')!.textContent).toBe('Someone else.');

    submit('app-edit-dialog form');
    http.expectOne('/api/products/1').flush({ ...lamp, name: 'Desk lamp', version: 1 });
    answerSummary();
    await answer({});
    expect(element.querySelector('app-edit-dialog')).toBeNull();
    expect(element.querySelector('.success')!.textContent).toContain('Desk lamp (A-1) saved');
  });

  it('deletes the selected entries, or all that match', async () => {
    answerSummary();
    await answer({});

    tick('tbody input');
    button('Delete selected').click();
    await fixture.whenStable();
    expect(element.querySelector('app-delete-dialog')!.textContent).toContain('Delete 1 entry?');
    button('Delete').click();
    const one = http.expectOne('/api/products/delete');
    expect(one.request.body).toEqual({ ids: [1] });
    one.flush({ deleted: 1 });
    answerSummary();
    await answer({}, { totalItems: 29 });
    expect(element.querySelector('.selection')).toBeNull();

    tick('thead input');
    button('Select all 29').click();
    TestBed.tick();
    button('Delete selected').click();
    await fixture.whenStable();
    expect(element.querySelector('app-delete-dialog')!.textContent).toContain('Delete 29 entries?');
    button('Delete').click();
    const all = http.expectOne('/api/products/delete');
    expect(all.request.body).toEqual({ filter: {} });
    all.flush({ deleted: 29 });
    answerSummary({ totalEntries: 0 });
    await answer({}, { items: [], totalItems: 0 });
  });

  it('goes to the last page if the current one no longer exists', async () => {
    answerSummary();
    await answer({});

    button('Page 2').click();
    // The first answer has no entries, so the page before it is requested.
    TestBed.tick();
    http
      .expectOne((r) => r.params.get('page') === '1')
      .flush({ items: [], page: 1, size: 25, totalItems: 25 });
    await new Promise((resolve) => setTimeout(resolve));
    await answer({ page: '0' }, { totalItems: 25 });
  });
});

it.each([
  [0, 3, [0, 1, 2]],
  [1, 730, [0, 1, 2, 3, 4, -1, 729]],
  [9, 730, [0, -1, 8, 9, 10, -2, 729]],
  [728, 730, [0, -1, 725, 726, 727, 728, 729]],
])('offers the right page numbers on page %i of %i', (page, count, expected) => {
  expect(pageItems(page, count)).toEqual(expected);
});
