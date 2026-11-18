package com.emsi.inventory;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"spring.cloud.config.enabled=false","eureka.client.enabled=false","app.seed-data=false"})
@AutoConfigureMockMvc
class ProductIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ProductRepository products;
    @BeforeEach void clean() { products.deleteAll(); }

    @Test void createSearchUpdateAndDelete() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"MON-01\",\"name\":\"Monitor\",\"unitPrice\":199.99,\"quantity\":10}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.unitPrice").value(199.99));
        Long id = products.findAll().get(0).id;
        mvc.perform(get("/api/products").param("search","mon")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku").value("MON-01"));
        mvc.perform(put("/api/products/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"MON-01\",\"name\":\"Updated monitor\",\"unitPrice\":210.50,\"quantity\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(5));
        mvc.perform(delete("/api/products/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());
        assertThat(products.count()).isZero();
    }

    @Test void rejectsNegativeStockAndInvalidPriceAndPagination() throws Exception {
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"MON-01\",\"name\":\"Monitor\",\"unitPrice\":0,\"quantity\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"MON-01\",\"name\":\"Monitor\",\"unitPrice\":1.001,\"quantity\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("size","101")).andExpect(status().isBadRequest());
        assertThat(products.count()).isZero();
    }

    @Test void rejectsDuplicateSku() throws Exception {
        String body = "{\"sku\":\"DUP-01\",\"name\":\"Mouse\",\"unitPrice\":20,\"quantity\":1}";
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        assertThat(products.count()).isEqualTo(1);
    }

    @Test void selectionPersistsWithoutChangingProductDetails() throws Exception {
        var product = products.saveAndFlush(new Product("SEL-01", "Selected monitor", new java.math.BigDecimal("120.50"), 7));
        mvc.perform(patch("/products/" + product.id + "/selection").contentType(MediaType.APPLICATION_JSON)
                .content("{\"selected\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.selected").value(true))
                .andExpect(jsonPath("$.unitPrice").value(120.50)).andExpect(jsonPath("$.quantity").value(7));
        assertThat(products.findById(product.id).orElseThrow().selected).isTrue();
        // Legacy billing clients may omit selected when updating the other fields.
        mvc.perform(put("/api/products/" + product.id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"SEL-01\",\"name\":\"Updated\",\"unitPrice\":125,\"quantity\":8}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.selected").value(true));
        mvc.perform(get("/products")).andExpect(jsonPath("$[0].selected").value(true));
        mvc.perform(patch("/api/products/" + product.id + "/selection").contentType(MediaType.APPLICATION_JSON)
                .content("{\"selected\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.selected").value(false));
        assertThat(products.findById(product.id).orElseThrow().selected).isFalse();
    }

    @Test void createsSelectedProductAndValidatesSelectionRequests() throws Exception {
        mvc.perform(post("/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sku\":\"SEL-02\",\"name\":\"Keyboard\",\"unitPrice\":50,\"quantity\":2,\"selected\":true}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.selected").value(true));
        Long id = products.findAll().get(0).id;
        for (String body : new String[]{"{}", "{\"selected\":null}"}) {
            mvc.perform(patch("/products/" + id + "/selection").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch("/products/999999/selection").contentType(MediaType.APPLICATION_JSON)
                .content("{\"selected\":true}")).andExpect(status().isNotFound());
        assertThat(products.findById(id).orElseThrow().selected).isTrue();
    }

    @Test void allowsAngularCorsPreflightAndActualRequests() throws Exception {
        for (String origin : new String[]{"http://localhost:4200", "http://127.0.0.1:4200"}) {
            mvc.perform(options("/products/1/selection").header("Origin", origin)
                    .header("Access-Control-Request-Method", "PATCH")
                    .header("Access-Control-Request-Headers", "content-type"))
                    .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(header().string("Access-Control-Allow-Methods", "PATCH"));
            mvc.perform(get("/products").header("Origin", origin))
                    .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
        mvc.perform(options("/products").header("Origin", "https://unrelated.example")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
    }
}
