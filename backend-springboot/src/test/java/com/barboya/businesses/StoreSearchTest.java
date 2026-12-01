package com.barboya.businesses;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StoreSearchTest extends CommerceFixtures {

    private Shop shop(String name, Double latitude) throws Exception {
        Shop shop = openShop(name);
        if (latitude != null) {
            Map<String, Object> data = new HashMap<>(businessData(name));
            data.put("latitude", latitude);
            data.put("longitude", -73.6153);
            saveBusiness(shop.owner(), data).andExpect(status().isOk());
        }
        return shop;
    }

    private ResultActions search(Account account, String query) throws Exception {
        return mvc.perform(get("/api/v1/catalog/businesses?" + query).header("Authorization", account.bearer()));
    }

    private List<String> names(Account account, String query) throws Exception {
        JsonNode items = body(search(account, query).andExpect(status().isOk()).andReturn()).get("items");
        List<String> names = new ArrayList<>();
        items.forEach(item -> names.add(item.get("name").asText()));
        return names;
    }

    @Test
    void sortsByDistanceOrPriceAndFiltersByPrice() throws Exception {
        // Un producto inventado aisla estos comercios de los de otras pruebas
        String dish = "zumo" + UUID.randomUUID().toString().substring(0, 8);
        Shop far = shop("Lejos " + dish, 5.99);
        Shop near = shop("Cerca " + dish, 5.934);
        Shop nowhere = shop("Sinpunto " + dish, null);
        addProduct(far, dish + " grande", 3000, null);
        addProduct(far, "Otra cosa", 500, null);
        addProduct(near, dish, 9000, null);
        addProduct(near, dish + " agotado", 100, 0);
        addProduct(nowhere, dish, 6000, null);
        Account customer = register(Role.CUSTOMER);
        String q = "q=" + dish;

        assertThat(names(customer, q + "&sort=NEAREST&lat=5.9333&lng=-73.6153"))
                .containsExactly("Cerca " + dish, "Lejos " + dish, "Sinpunto " + dish);
        search(customer, q + "&sort=NEAREST&lat=5.9333&lng=-73.6153")
                .andExpect(jsonPath("$.items[0].distanceKm").value(0.08))
                .andExpect(jsonPath("$.items[2].distanceKm").doesNotExist());
        // El precio es el de los productos que coinciden y se pueden pedir
        assertThat(names(customer, q + "&sort=CHEAPEST"))
                .containsExactly("Lejos " + dish, "Sinpunto " + dish, "Cerca " + dish);
        search(customer, q + "&sort=CHEAPEST").andExpect(jsonPath("$.items[0].fromPriceCop").value(3000))
                .andExpect(jsonPath("$.items[2].fromPriceCop").value(9000));
        assertThat(names(customer, q + "&maxPrice=6000&sort=CHEAPEST"))
                .containsExactly("Lejos " + dish, "Sinpunto " + dish);
        search(customer, q + "&maxPrice=6000&size=1").andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void aSearchByShopNameShowsItsCheapestProduct() throws Exception {
        String name = "Nombre" + UUID.randomUUID().toString().substring(0, 8);
        Shop shop = shop(name, null);
        addProduct(shop, "Plato", 7000, null);
        addProduct(shop, "Tinto", 1500, null);

        search(register(Role.CUSTOMER), "q=" + name.toLowerCase())
                .andExpect(jsonPath("$.items[0].fromPriceCop").value(1500));
    }

    @Test
    void nearestNeedsAValidLocation() throws Exception {
        Account customer = register(Role.CUSTOMER);

        search(customer, "sort=NEAREST").andExpect(jsonPath("$.code").value("LOCATION_REQUIRED"));
        search(customer, "lat=5.9").andExpect(jsonPath("$.code").value("INVALID_SEARCH"));
        search(customer, "lat=NaN&lng=1&sort=NEAREST").andExpect(jsonPath("$.code").value("INVALID_LOCATION"));
        search(customer, "maxPrice=-1").andExpect(jsonPath("$.code").value("INVALID_SEARCH"));
        search(customer, "sort=OTRO").andExpect(status().isBadRequest());
    }
}
