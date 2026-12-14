package com.backend.wms.controller;

import com.backend.wms.dto.AdjustStockRequest;
import com.backend.wms.dto.StockDto;
import com.backend.wms.entity.*;
import com.backend.wms.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Transactional
class StockIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private StockRepository stockRepository;

    @Autowired
    private StockMovementRepository movementRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private LocationRepository locationRepository;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private UserRepository userRepository;

    private Warehouse savedWarehouse;
    private Product savedProduct;
    private Location savedLocation;
    private Batch savedBatch;
    private User managerUser;

    @BeforeEach
    void setUp() {
        User manager = User.builder()
                .username("stock_manager_it@wms.pl")
                .passwordHash("encoded_password")
                .email("stock_manager_it@wms.pl")
                .role("MANAGER")
                .enabled(true)
                .build();
        managerUser = userRepository.save(manager);

        Warehouse warehouse = new Warehouse();
        warehouse.setName("Magazyn Centralny IT");
        warehouse.setAddress("ul. Przemysłowa 5");
        savedWarehouse = warehouseRepository.save(warehouse);

        Category category = new Category();
        category.setCategoryName("Komponenty IT");
        Category savedCategory = categoryRepository.save(category);

        Product product = new Product();
        product.setProductName("Terminal magazynowy");
        product.setProductSku("SKU-TRM-999");
        product.setUnit("szt.");
        product.setMinStock(5);
        product.setCategory(savedCategory);
        savedProduct = productRepository.save(product);

        Location location = new Location();
        location.setWarehouse(savedWarehouse);
        location.setZone("B");
        location.setAisle("02");
        location.setRack("R2");
        location.setShelf("S1");
        location.setBin("B4");
        location.setCapacity(200);
        location.setCode("B-02-R2-S1-B4");
        savedLocation = locationRepository.save(location);

        Batch batch = new Batch();
        batch.setProduct(savedProduct);
        batch.setLotNumber("LOT-IT-2026");
        batch.setExpiryDate(LocalDate.now().plusYears(1));
        savedBatch = batchRepository.save(batch);
    }

    @Test
    void shouldAdjustStockAndRecordMovement() throws Exception {
        var request = new AdjustStockRequest(
                savedLocation.getId(),
                savedProduct.getId(),
                savedBatch.getId(),
                50,
                "Inwentaryzacja otwarcia"
        );

        String responseJson = mockMvc.perform(post("/api/v1/stocks/adjustments")
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(50))
                .andExpect(jsonPath("$.locationId").value(savedLocation.getId()))
                .andExpect(jsonPath("$.productId").value(savedProduct.getId()))
                .andExpect(jsonPath("$.batchId").value(savedBatch.getId()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        StockDto adjusted = objectMapper.readValue(responseJson, StockDto.class);

        Stock savedStock = stockRepository.findById(adjusted.stockId()).orElseThrow();
        assertThat(savedStock.getQuantity()).isEqualTo(50);

        List<StockMovement> movements = movementRepository.findAll().stream()
                .filter(m -> m.getProduct().getId().equals(savedProduct.getId()))
                .toList();

        assertThat(movements).hasSize(1);
        assertThat(movements.getFirst().getMovementType()).isEqualTo(StockMovement.ADJUSTMENT);
        assertThat(movements.getFirst().getQuantity()).isEqualTo(50);
        assertThat(movements.getFirst().getComment()).isEqualTo("Inwentaryzacja otwarcia");
        assertThat(movements.getFirst().getUser().getId()).isEqualTo(managerUser.getId());
    }

    @Test
    void shouldReturnConflictWhenNewQuantityIsLowerThanReserved() throws Exception {
        Stock existingStock = new Stock();
        existingStock.setLocation(savedLocation);
        existingStock.setProduct(savedProduct);
        existingStock.setBatch(savedBatch);
        existingStock.setQuantity(20);
        existingStock.setReservedQuantity(15);
        stockRepository.save(existingStock);

        var invalidRequest = new AdjustStockRequest(
                savedLocation.getId(),
                savedProduct.getId(),
                savedBatch.getId(),
                10,
                "Próba korekty poniżej rezerwacji"
        );

        mockMvc.perform(post("/api/v1/stocks/adjustments")
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldForbidStockAdjustmentForWorker() throws Exception {
        User worker = User.builder()
                .id(999L)
                .username("worker_it@wms.pl")
                .role("WORKER")
                .enabled(true)
                .build();

        var request = new AdjustStockRequest(
                savedLocation.getId(),
                savedProduct.getId(),
                savedBatch.getId(),
                30,
                "Nieuprawniona korekta"
        );

        mockMvc.perform(post("/api/v1/stocks/adjustments")
                        .with(user(worker))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldFetchFilteredStocksUsingWebTestClient() {
        Stock stock = new Stock();
        stock.setLocation(savedLocation);
        stock.setProduct(savedProduct);
        stock.setBatch(savedBatch);
        stock.setQuantity(42);
        stock.setReservedQuantity(0);
        stockRepository.save(stock);

        WebTestClient client = MockMvcWebTestClient.bindToApplicationContext(context)
                .apply(springSecurity())
                .defaultRequest(get("/").with(user(managerUser)))
                .build();

        client.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/stocks")
                        .queryParam("productId", savedProduct.getId())
                        .queryParam("warehouseId", savedWarehouse.getId())
                        .build())
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(StockDto.class)
                .hasSize(1);
    }
}