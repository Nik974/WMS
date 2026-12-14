package com.backend.wms.controller;

import com.backend.wms.dto.CreateInboundOrderDto;
import com.backend.wms.dto.InboundItemDto;
import com.backend.wms.dto.InboundOrderDto;
import com.backend.wms.dto.ReceiveInboundRequest;
import com.backend.wms.entity.*;
import com.backend.wms.repository.*;
import com.backend.wms.service.AuditLogService;
import com.backend.wms.service.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Transactional
class InboundOrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InboundOrderRepository inboundOrderRepository;

    @Autowired
    private SupplierRepository supplierRepository;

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

    @MockitoBean
    private StockService stockService;

    @MockitoBean
    private AuditLogService auditLogService;

    private Supplier savedSupplier;
    private Warehouse savedWarehouse;
    private Product savedProduct;
    private Location savedLocation;
    private Batch savedBatch;
    private User managerUser;

    @BeforeEach
    void setUp() {
        Supplier supplier = new Supplier();
        supplier.setSupplierName("SUPPLIER TEST");
        supplier.setTaxId("PL1234567890");
        savedSupplier = supplierRepository.save(supplier);

        Warehouse warehouse = new Warehouse();
        warehouse.setName("warehouse - test");
        warehouse.setAddress("test-street");
        savedWarehouse = warehouseRepository.save(warehouse);

        Category category = new Category();
        category.setCategoryName("test - category");
        Category savedCategory = categoryRepository.save(category);

        Product product = new Product();
        product.setProductName("Product-testName");
        product.setProductSku("SKU-test-001");
        product.setUnit("pcs.");
        product.setMinStock(5);
        product.setCategory(savedCategory);
        savedProduct = productRepository.save(product);

        Location location = new Location();
        location.setWarehouse(savedWarehouse);
        location.setZone("A");
        location.setAisle("01");
        location.setRack("R1");
        location.setShelf("S1");
        location.setBin("B1");
        location.setCapacity(100);
        location.setCode("A-01-R1-S1-B1");
        savedLocation = locationRepository.save(location);

        Batch batch = new Batch();
        batch.setProduct(savedProduct);
        batch.setSupplier(savedSupplier);
        batch.setLotNumber("LOT-2026-001");
        batch.setExpiryDate(LocalDate.now().plusMonths(12));
        savedBatch = batchRepository.save(batch);

        managerUser = new User();
        managerUser.setId(1L);
        managerUser.setUsername("manager@wms.pl");
        managerUser.setRole("MANAGER");
    }

    @Test
    void shouldCreateInboundOrder() throws Exception {
        var itemDto = new InboundItemDto(
                null,
                null,
                savedProduct.getId(),
                20,
                savedProduct.getProductName()
        );
        var requestDto = new CreateInboundOrderDto(
                savedWarehouse.getId(),
                savedSupplier.getId(),
                savedSupplier.getSupplierName(),
                null,
                null,
                List.of(itemDto)
        );

        String responseJson = mockMvc.perform(post("/api/v1/inbound-orders")
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.warehouseId").value(savedWarehouse.getId()))
                .andExpect(jsonPath("$.supplierId").value(savedSupplier.getId()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        InboundOrderDto created = objectMapper.readValue(responseJson, InboundOrderDto.class);

        InboundOrder savedOrder = inboundOrderRepository.findById(created.orderId()).orElseThrow();
        assertThat(savedOrder.getStatus()).isEqualTo(InboundStatus.NEW);
        assertThat(savedOrder.getItems()).hasSize(1);
        assertThat(savedOrder.getItems().getFirst().getQuantity()).isEqualTo(20);
    }

    @Test
    void shouldReceiveInboundOrderAndUpdateStock() throws Exception {
        var itemDto = new InboundItemDto(
                null,
                null,
                savedProduct.getId(),
                15,
                savedProduct.getProductName()
        );
        var createDto = new CreateInboundOrderDto(
                savedWarehouse.getId(),
                savedSupplier.getId(),
                savedSupplier.getSupplierName(),
                null,
                null,
                List.of(itemDto)
        );

        String createResponseJson = mockMvc.perform(post("/api/v1/inbound-orders")
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDto)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        InboundOrderDto created = objectMapper.readValue(createResponseJson, InboundOrderDto.class);
        Long createdItemId = created.items().getFirst().id();

        var line = new ReceiveInboundRequest.Line(
                createdItemId,
                savedLocation.getId(),
                savedBatch.getId()
        );
        var receiveRequest = new ReceiveInboundRequest(List.of(line));

        mockMvc.perform(post("/api/v1/inbound-orders/{id}/receive", created.orderId())
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(receiveRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        InboundOrder receivedOrder = inboundOrderRepository.findById(created.orderId()).orElseThrow();
        assertThat(receivedOrder.getStatus()).isEqualTo(InboundStatus.RECEIVED);

        verify(stockService).receive(
                any(Location.class),
                any(Product.class),
                any(Batch.class),
                eq(15),
                eq(created.orderId()),
                eq(managerUser.getId())
        );
    }

    @Test
    void shouldForbidCreatingInboundOrderForUnauthorizedRole() throws Exception {
        User worker = new User();
        worker.setId(2L);
        worker.setUsername("worker@wms.pl");
        worker.setRole("WORKER");

        var itemDto = new InboundItemDto(
                null,
                null,
                savedProduct.getId(),
                5,
                savedProduct.getProductName()
        );
        var requestDto = new CreateInboundOrderDto(
                savedWarehouse.getId(),
                savedSupplier.getId(),
                savedSupplier.getSupplierName(),
                null,
                null,
                List.of(itemDto)
        );

        mockMvc.perform(post("/api/v1/inbound-orders")
                        .with(user(worker))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldFetchInboundOrdersUsingWebTestClient() {
        WebTestClient client = MockMvcWebTestClient.bindToApplicationContext(context)
                .apply(springSecurity())
                .defaultRequest(get("/").with(user(managerUser)))
                .build();

        client.get()
                .uri("/api/v1/inbound-orders")
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(InboundOrderDto.class);
    }
}