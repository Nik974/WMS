package com.backend.wms.controller;

import com.backend.wms.dto.CreateOutboundOrderDto;
import com.backend.wms.dto.OutboundItemDto;
import com.backend.wms.dto.OutboundOrderDto;
import com.backend.wms.entity.*;
import com.backend.wms.repository.*;
import com.backend.wms.service.AuditLogService;
import com.backend.wms.service.StockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.client.MockMvcWebTestClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@AutoConfigureWebTestClient
@Transactional
class OutboundOrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OutboundOrderRepository outboundOrderRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @MockitoBean
    private StockService stockService;

    @MockitoBean
    private AuditLogService auditLogService;

    @Autowired
    private WebApplicationContext context;

    private Customer savedCustomer;
    private Warehouse savedWarehouse;
    private Product savedProduct;
    private User managerUser;

    @BeforeEach
    void setUp() {
        Customer customer = new Customer();
        customer.setCustomerName("test-customer");
        savedCustomer = customerRepository.save(customer);

        Warehouse warehouse = new Warehouse();
        warehouse.setName("test- warehouse");
        warehouse.setAddress("street-test");
        savedWarehouse = warehouseRepository.save(warehouse);

        Category category = new Category();
        category.setCategoryName("category-testName");
        Category savedCategory = categoryRepository.save(category);

        Product product = new Product();
        product.setProductName("TestProduct");
        product.setProductSku("SKU-TEST-001");
        product.setUnit("psc.");
        product.setMinStock(10);
        product.setCategory(savedCategory);
        savedProduct = productRepository.save(product);

        managerUser = new User();
        managerUser.setId(1L);
        managerUser.setUsername("manager@wms.pl");
        managerUser.setRole("MANAGER");
    }

    @Test
    void shouldCreateOutboundOrder() throws Exception {
        var itemDto = new OutboundItemDto(
                null,
                null,
                savedProduct.getId(),
                10,
                savedProduct.getProductName()
        );
        var requestDto = new CreateOutboundOrderDto(
                null,
                savedWarehouse.getId(),
                savedCustomer.getId(),
                savedCustomer.getCustomerName(),
                null,
                null,
                List.of(itemDto)
        );

        String responseJson = mockMvc.perform(post("/api/v1/outbound-orders")
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andExpect(jsonPath("$.warehouseId").value(savedWarehouse.getId()))
                .andExpect(jsonPath("$.customerId").value(savedCustomer.getId()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        OutboundOrderDto created = objectMapper.readValue(responseJson, OutboundOrderDto.class);

        OutboundOrder savedOrder = outboundOrderRepository.findById(created.id()).orElseThrow();
        assertThat(savedOrder.getStatus()).isEqualTo(OutboundStatus.NEW);
        assertThat(savedOrder.getItems()).hasSize(1);
        assertThat(savedOrder.getItems().getFirst().getQuantity()).isEqualTo(10);
    }

    @Test
    void shouldTransitionStatusToShippedAndDeductStock() throws Exception {
        var itemDto = new OutboundItemDto(
                null,
                null,
                savedProduct.getId(),
                5,
                savedProduct.getProductName()
        );
        var requestDto = new CreateOutboundOrderDto(
                null,
                savedWarehouse.getId(),
                savedCustomer.getId(),
                savedCustomer.getCustomerName(),
                null,
                null,
                List.of(itemDto)
        );

        String responseJson = mockMvc.perform(post("/api/v1/outbound-orders")
                        .with(user(managerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        OutboundOrderDto created = objectMapper.readValue(responseJson, OutboundOrderDto.class);

        mockMvc.perform(patch("/api/v1/outbound-orders/{id}/status", created.id())
                        .with(user(managerUser))
                        .param("status", "IN_TRANSIT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

        mockMvc.perform(patch("/api/v1/outbound-orders/{id}/status", created.id())
                        .with(user(managerUser))
                        .param("status", "SHIPPED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));

        verify(stockService).ship(any(OutboundOrder.class), eq(managerUser.getId()));
    }

    @Test
    void shouldForbidCreatingOrderForUnauthorizedRole() throws Exception {
        User worker = new User();
        worker.setId(2L);
        worker.setUsername("worker@wms.pl");
        worker.setRole("WORKER");

        var itemDto = new OutboundItemDto(
                null,
                null,
                savedProduct.getId(),
                2,
                savedProduct.getProductName()
        );
        var requestDto = new CreateOutboundOrderDto(
                null,
                savedWarehouse.getId(),
                savedCustomer.getId(),
                savedCustomer.getCustomerName(),
                null,
                null,
                List.of(itemDto)
        );

        mockMvc.perform(post("/api/v1/outbound-orders")
                        .with(user(worker))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestDto)))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldFetchOrdersUsingWebTestClient() {
        WebTestClient client = MockMvcWebTestClient.bindToApplicationContext(context)
                .apply(springSecurity())
                .defaultRequest(get("/").with(user(managerUser)))
                .build();

        client.get()
                .uri("/api/v1/outbound-orders")
                .accept(MediaType.APPLICATION_JSON)
                .exchange()
                .expectStatus().isOk()
                .expectBodyList(OutboundOrderDto.class);
    }
}