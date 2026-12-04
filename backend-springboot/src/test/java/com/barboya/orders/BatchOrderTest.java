package com.barboya.orders;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BatchOrderTest extends CommerceFixtures {

    @Autowired private JdbcTemplate jdbc;

    private Map<String, Object> line(Shop shop, UUID product, int total) {
        return orderData(shop, product, 1, "PICKUP", total);
    }

    private ResultActions buy(Account customer, String key, List<Map<String, Object>> orders) throws Exception {
        return mvc.perform(postJson("/api/v1/orders/batch", Map.of("orders", orders))
                .header("Authorization", customer.bearer()).header("Idempotency-Key", key));
    }

    private int count(Account customer) {
        return jdbc.queryForObject("select count(*) from orders where customer_id = ?", Integer.class, customer.id());
    }

    private int stock(UUID product) {
        return jdbc.queryForObject("select stock from products where id = ?", Integer.class, product);
    }

    @Test
    void oneOrderPerStoreAndRepeatingDoesNotDuplicate() throws Exception {
        Shop first = openShop("Uno " + UUID.randomUUID());
        Shop second = openShop("Dos " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        var orders = List.of(line(first, addProduct(first, "Pan", 5000, null), 5000),
                line(second, addProduct(second, "Leche", 4000, null), 4000));
        String key = UUID.randomUUID().toString();

        buy(customer, key, orders).andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(2));
        buy(customer, key, orders).andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(2));

        assertThat(count(customer)).isEqualTo(2);
    }

    @Test
    void ifOneStoreFailsNothingIsOrderedNorReserved() throws Exception {
        Shop first = openShop("Entero " + UUID.randomUUID());
        Shop second = openShop("Agotado " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        UUID bread = addProduct(first, "Pan", 5000, 3);
        UUID milk = addProduct(second, "Leche", 4000, 0);

        buy(customer, UUID.randomUUID().toString(), List.of(line(first, bread, 5000), line(second, milk, 4000)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OUT_OF_STOCK"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Agotado")));

        assertThat(count(customer)).isZero();
        assertThat(stock(bread)).isEqualTo(3);
    }

    @Test
    void itNeedsDifferentStoresAndAValidKey() throws Exception {
        Shop shop = openShop("Solo " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        var order = line(shop, addProduct(shop, "Pan", 5000, null), 5000);

        buy(customer, UUID.randomUUID().toString(), List.of(order, order))
                .andExpect(jsonPath("$.code").value("DUPLICATE_BUSINESS"));
        buy(customer, UUID.randomUUID().toString(), List.of(order)).andExpect(status().isBadRequest());
        buy(customer, "x".repeat(61), List.of(order, order))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        buy(shop.owner(), UUID.randomUUID().toString(), List.of(order, order)).andExpect(status().isForbidden());
    }
}
