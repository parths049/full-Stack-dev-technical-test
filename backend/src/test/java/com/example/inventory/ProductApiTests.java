package com.example.inventory;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.example.inventory.model.Product;
import com.example.inventory.repository.ProductRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the whole API against a real PostgreSQL. Needs Docker. */
@SpringBootTest
@AutoConfigureMockMvc
class ProductApiTests {

	private static final LocalDate TODAY = LocalDate.now(ZoneOffset.UTC);

	@Autowired
	private MockMvc mvc;

	@Autowired
	private ProductRepository products;

	@BeforeEach
	void emptyDatabase() {
		this.products.deleteAllInBatch();
	}

	@Test
	void importsListsAndSummarizes() throws Exception {
		importFile(inventory()).andExpect(status().isOk())
			.andExpect(jsonPath("$.totalRows").value(4))
			.andExpect(jsonPath("$.importedRows").value(3))
			.andExpect(jsonPath("$.invalidRows").value(1))
			.andExpect(jsonPath("$.issues[0].row").value(5));

		this.mvc.perform(get("/api/products?sort=stockAgeDays&direction=desc&size=2"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalItems").value(3))
			.andExpect(jsonPath("$.items[*].stockAgeDays", contains(30, 20)))
			.andExpect(jsonPath("$.items[0].purchaseDate").value(TODAY.minusDays(30).toString()));
		this.mvc.perform(get("/api/products?sort=stockAgeDays&direction=desc&size=2&page=1"))
			.andExpect(jsonPath("$.items[*].stockAgeDays", contains(10)));
		this.mvc.perform(get("/api/products?sort=name&direction=asc"))
			.andExpect(jsonPath("$.items[*].name", contains("chair", "Lamp", "Lamp")));

		this.mvc.perform(get("/api/products/summary"))
			.andExpect(jsonPath("$.totalProducts").value(2))
			.andExpect(jsonPath("$.totalEntries").value(3))
			.andExpect(jsonPath("$.totalValue").value(140.5))
			.andExpect(jsonPath("$.averageStockAgeDays").value(20.0))
			.andExpect(jsonPath("$.oldestStockAgeDays").value(30));
	}

	@Test
	void importingTheSameFileAgainReportsDuplicatesAndStoresNothing() throws Exception {
		importFile(inventory());

		importFile(inventory()).andExpect(status().isOk())
			.andExpect(jsonPath("$.importedRows").value(0))
			.andExpect(jsonPath("$.duplicateRows").value(3))
			.andExpect(jsonPath("$.issues[0].type").value("DUPLICATE"))
			.andExpect(jsonPath("$.issues[0].message", containsString("already in the inventory")));
		this.mvc.perform(get("/api/products")).andExpect(jsonPath("$.totalItems").value(3));
	}

	@Test
	void storesTheGoodRowsOfAFileThatAlsoHasStoredDuplicatesAndBadRows() throws Exception {
		importFile(inventory());
		String date = TODAY.minusDays(30).toString();

		importFile(WorkbookBuilder.xlsx()
			.headers()
			.row("NEW-1", "Vase", "Home", date, 5, 1)
			.row("A-1", "Lamp", "Home", date, 10.25, 2)
			.row("NEW-2", "Rug", "Home", date, "cheap", 1)
			.row("NEW-3", "Clock", "Home", date, 7, 1)
			.build()).andExpect(status().isOk())
			.andExpect(jsonPath("$.importedRows").value(2))
			.andExpect(jsonPath("$.duplicateRows").value(1))
			.andExpect(jsonPath("$.invalidRows").value(1))
			.andExpect(jsonPath("$.issues[*].row", contains(3, 4)));
		this.mvc.perform(get("/api/products?sort=sku&direction=desc&size=2"))
			.andExpect(jsonPath("$.totalItems").value(5))
			.andExpect(jsonPath("$.items[*].sku", contains("NEW-3", "NEW-1")));
	}

	@Test
	void reportsAFileWithOnlyBadRows() throws Exception {
		importFile(WorkbookBuilder.xlsx().headers().row("A-1", "Lamp", "Home", "soon", 1, 1).build())
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.importedRows").value(0))
			.andExpect(jsonPath("$.invalidRows").value(1));
	}

	@Test
	void simultaneousImportsStoreEveryEntryOnce() throws Exception {
		// The opposite order in the second file would deadlock if rows were inserted as they come.
		WorkbookBuilder ascending = WorkbookBuilder.xlsx().headers();
		WorkbookBuilder descending = WorkbookBuilder.xlsx().headers();
		for (int i = 0; i < 300; i++) {
			ascending.row("SKU-" + i, "Lamp", "Home", TODAY.toString(), 1, 1);
			descending.row("SKU-" + (299 - i), "Lamp", "Home", TODAY.toString(), 1, 1);
		}
		byte[] first = ascending.build();
		byte[] second = descending.build();

		try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
			List<Future<ResultActions>> imports = executor.invokeAll(List.of(() -> importFile(first),
					() -> importFile(second), () -> importFile(first), () -> importFile(second)));
			for (Future<ResultActions> result : imports) {
				result.get().andExpect(status().isOk());
			}
		}

		this.mvc.perform(get("/api/products")).andExpect(jsonPath("$.totalItems").value(300));
	}

	@Test
	void filtersTheList() throws Exception {
		importFile(assortment());

		expectSkus("", "A_1", "A21", "B-1", "C-1");
		expectSkus("search=LAMP", "A21", "A_1");
		expectSkus("search=lamp garden", "A21");
		expectSkus("search=100%", "C-1");
		expectSkus("sku=a_", "A_1");
		expectSkus("sku=a&skuMatch=STARTS_WITH", "A_1", "A21");
		expectSkus("name=lamp&nameMatch=ENDS_WITH", "A_1", "A21");
		expectSkus("name=lamp&nameMatch=NOT_CONTAINS", "B-1", "C-1");
		expectSkus("name=DESK LAMP&nameMatch=EQUALS", "A_1");
		expectSkus("category=Home, Garden", "A21");
		expectSkus("category=Home, Garden&category=Office", "A21", "B-1");
		expectSkus("minPrice=10&maxPrice=20", "A_1", "A21");
		expectSkus("maxQuantity=0", "C-1");
		expectSkus("minAge=20&maxAge=30", "A21", "B-1");
		expectSkus("purchasedFrom=" + TODAY.minusDays(10) + "&purchasedTo=" + TODAY, "A_1", "C-1");
		expectSkus("search=lamp&minPrice=15&category=Home, Garden", "A21");
		expectSkus("search=nothing");

		this.mvc.perform(get("/api/products?minAge=-1")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/products?minPrice=cheap")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/products?nameMatch=LIKE")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/products/categories"))
			.andExpect(jsonPath("$[*].name", contains("Home", "Home, Garden", "Office")))
			.andExpect(jsonPath("$[0].entries").value(2));
	}

	@Test
	void editsAnEntry() throws Exception {
		importFile(inventory());
		Product product = find("B-1");
		String date = TODAY.minusDays(3).toString();

		update(product.getId(), 0, "B-2", date, "12.50", 0).andExpect(status().isOk())
			.andExpect(jsonPath("$.sku").value("B-2"))
			.andExpect(jsonPath("$.unitPrice").value(12.5))
			.andExpect(jsonPath("$.stockAgeDays").value(3))
			.andExpect(jsonPath("$.version").value(1));
		update(product.getId(), 0, "B-3", date, "1", 0).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail", containsString("Someone else changed this entry")));
		update(product.getId(), 1, "A-1", TODAY.minusDays(30).toString(), "1", 1).andExpect(status().isConflict())
			.andExpect(jsonPath("$.detail", containsString("Another entry already has SKU A-1")));
		update(product.getId(), 1, "B-2", TODAY.plusDays(1).toString(), "1", 1)
			.andExpect(status().isUnprocessableContent());
		update(product.getId(), 1, " ", date, "-1", 1).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.detail", containsString("sku must not be blank")))
			.andExpect(jsonPath("$.detail", containsString("unitPrice must be")));
		update(0, 0, "B-2", date, "1", 1).andExpect(status().isNotFound());

		assertThat(find("B-2").getUnitPrice()).isEqualByComparingTo("12.50");
	}

	@Test
	void deletesChosenEntries() throws Exception {
		importFile(assortment());

		delete("{\"ids\": [%d, %d, 0]}".formatted(find("A_1").getId(), find("B-1").getId())).andExpect(status().isOk())
			.andExpect(jsonPath("$.deleted").value(2));
		expectSkus("", "A21", "C-1");
	}

	@Test
	void deletesEverythingThatMatchesAFilter() throws Exception {
		importFile(assortment());

		delete("{\"filter\": {\"search\": \"lamp\", \"maxAge\": 25}}").andExpect(jsonPath("$.deleted").value(2));
		expectSkus("", "B-1", "C-1");
		for (String unclear : List.of("{}", "{\"ids\": []}", "{\"ids\": [1], \"filter\": {}}",
				"{\"filter\": {\"serach\": \"desk\"}}")) {
			delete(unclear).andExpect(status().isBadRequest());
		}
		expectSkus("", "B-1", "C-1");
		delete("{\"filter\": {}}").andExpect(jsonPath("$.deleted").value(2));
	}

	@Test
	void emptyInventory() throws Exception {
		this.mvc.perform(get("/api/products/summary"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalProducts").value(0))
			.andExpect(jsonPath("$.averageStockAgeDays").value(0));
	}

	@Test
	void answersBadRequestsWithProblemDetails() throws Exception {
		importFile("sku,name".getBytes()).andExpect(status().isUnprocessableContent())
			.andExpect(jsonPath("$.detail", containsString("not a readable Excel workbook")));
		this.mvc.perform(multipart("/api/products/import")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/products?sort=id;drop")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/products?size=1000")).andExpect(status().isBadRequest());
		this.mvc.perform(get("/api/products?direction=up")).andExpect(status().isBadRequest());
	}

	private ResultActions importFile(byte[] content) throws Exception {
		return this.mvc.perform(multipart("/api/products/import")
			.file(new MockMultipartFile("file", "inventory.xlsx", null, content)));
	}

	private void expectSkus(String query, String... skus) throws Exception {
		MockHttpServletRequestBuilder request = get("/api/products");
		for (String parameter : query.isEmpty() ? new String[0] : query.split("&")) {
			String[] pair = parameter.split("=", 2);
			request.param(pair[0], pair[1]);
		}
		this.mvc.perform(request)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalItems").value(skus.length))
			.andExpect(jsonPath("$.items[*].sku", containsInAnyOrder(skus)));
	}

	private Product find(String sku) {
		return this.products.findAll().stream().filter(product -> product.getSku().equals(sku)).findFirst().orElseThrow();
	}

	private ResultActions update(long id, long version, String sku, String date, String price, int quantity)
			throws Exception {
		return this.mvc.perform(put("/api/products/" + id).contentType(MediaType.APPLICATION_JSON).content("""
				{"sku": "%s", "name": "Chair", "category": "Home", "purchaseDate": "%s", "unitPrice": %s,
				 "quantity": %d, "version": %d}""".formatted(sku, date, price, quantity, version)));
	}

	private ResultActions delete(String body) throws Exception {
		return this.mvc.perform(post("/api/products/delete").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private static byte[] assortment() {
		return WorkbookBuilder.xlsx()
			.headers()
			.row("A_1", "Desk lamp", "Home", TODAY.minusDays(10).toString(), 10, 5)
			.row("A21", "Path lamp", "Home, Garden", TODAY.minusDays(20).toString(), 20, 5)
			.row("B-1", "Chair", "Office", TODAY.minusDays(30).toString(), 50.5, 5)
			.row("C-1", "100% wool rug", "Home", TODAY.toString(), 99, 0)
			.build();
	}

	private static byte[] inventory() {
		return WorkbookBuilder.xlsx()
			.headers()
			.row("A-1", "Lamp", "Home", TODAY.minusDays(30).toString(), 10.25, 2)
			.row("A-1", "Lamp", "Home", TODAY.minusDays(20).toString(), 10, 2)
			.row("B-1", "chair", "Home", TODAY.minusDays(10).toString(), 50, "=1+1")
			.row("C-1", "Desk", "Home", TODAY.toString(), "=1/0", 1)
			.build();
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class Database {

		@Bean
		@ServiceConnection
		PostgreSQLContainer postgres() {
			return new PostgreSQLContainer("postgres:18-alpine");
		}

	}

}
