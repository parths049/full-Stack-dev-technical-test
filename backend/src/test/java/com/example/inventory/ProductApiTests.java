package com.example.inventory;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
