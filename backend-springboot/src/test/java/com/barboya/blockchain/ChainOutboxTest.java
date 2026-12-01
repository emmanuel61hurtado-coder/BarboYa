package com.barboya.blockchain;

import com.barboya.support.CommerceFixtures;
import com.barboya.users.Role;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La cola hacia la cadena, con la cadena simulada solo en la prueba. */
@TestPropertySource(properties = {
        "barboya.blockchain.enabled=true",
        "barboya.blockchain.job-enabled=false",
        "barboya.blockchain.salt=sal-de-prueba-0123456789",
        "barboya.blockchain.private-key=0x59c6995e998f97a5a0044966f0945389dc9e86dae88c7a8412f4603b6b78690d",
        "barboya.blockchain.order-verification-address=0x0000000000000000000000000000000000000001",
        "barboya.blockchain.reputation-address=0x0000000000000000000000000000000000000002"})
class ChainOutboxTest extends CommerceFixtures {

    @Autowired private ChainService chain;
    @Autowired private ChainAnchorRepository anchors;
    @Autowired private JdbcTemplate jdbc;
    @MockBean private ChainGateway gateway;

    @BeforeEach
    void emptyQueue() {
        jdbc.update("delete from chain_anchors");
    }

    private String delivered(Shop shop, Account customer) throws Exception {
        UUID product = addProduct(shop, "Plato", 8000, null);
        JsonNode order = placed(customer, orderData(shop, product, 1, "PICKUP", 8000));
        String id = order.get("id").asText();
        merchantAction(shop, id, "accept", Map.of("prepMinutes", 5));
        merchantAction(shop, id, "ready", Map.of());
        merchantAction(shop, id, "deliver", Map.of("pin", order.get("deliveryPin").asText()))
                .andExpect(status().isOk());
        return id;
    }

    private List<ChainAnchor> queued(String subject) {
        return anchors.findBySubjectIdOrderBySequence(UUID.fromString(subject));
    }

    @Test
    void aDeliveryIsQueuedWithOnlyDigestsAndConfirmedLater() throws Exception {
        Shop shop = openShop("Cadena " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        String order = delivered(shop, customer);

        ChainAnchor anchor = queued(order).getFirst();
        assertThat(anchor.getStatus()).isEqualTo(ChainAnchor.Status.PENDING);
        assertThat(anchor.getRefHash()).matches("^0x[0-9a-f]{64}$")
                .doesNotContain(order.replace("-", ""));
        assertThat(anchor.getDataHash()).matches("^0x[0-9a-f]{64}$").isNotEqualTo(anchor.getRefHash());

        when(gateway.send(any())).thenReturn("0x" + "a".repeat(64));
        when(gateway.result(any())).thenReturn(Optional.empty(), Optional.of(true));
        assertThat(chain.processNext()).isTrue();
        assertThat(queued(order).getFirst().getStatus()).isEqualTo(ChainAnchor.Status.SENT);
        assertThat(chain.processNext()).isFalse();
        assertThat(chain.processNext()).isTrue();
        assertThat(queued(order).getFirst().getStatus()).isEqualTo(ChainAnchor.Status.CONFIRMED);
        assertThat(chain.processNext()).isFalse();
    }

    @Test
    void aChainThatIsDownNeitherBlocksSalesNorLosesRecords() throws Exception {
        Shop shop = openShop("Caida " + UUID.randomUUID());
        String order = delivered(shop, register(Role.CUSTOMER));
        when(gateway.send(any())).thenThrow(new IOException("sin conexion"));

        for (int i = 0; i < ChainAnchor.MAX_ATTEMPTS; i++) {
            assertThat(chain.processNext()).isFalse();
        }
        ChainAnchor failed = queued(order).getFirst();
        assertThat(failed.getStatus()).isEqualTo(ChainAnchor.Status.FAILED);
        assertThat(failed.getLastError()).isEqualTo("sin conexion");

        Account admin = accountWithRole(Role.ADMIN);
        mvc.perform(get("/api/v1/admin/blockchain").header("Authorization", admin.bearer()))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.failed").value(1));
        mvc.perform(get("/api/v1/admin/blockchain").header("Authorization", shop.owner().bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(postJson("/api/v1/admin/blockchain/" + failed.getId() + "/retry", Map.of())
                .header("Authorization", admin.bearer())).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(postJson("/api/v1/admin/blockchain/" + failed.getId() + "/retry", Map.of())
                .header("Authorization", admin.bearer())).andExpect(jsonPath("$.code").value("NOT_FAILED"));
    }

    @Test
    void aRecordThatAlreadyReachedTheChainIsNotSentTwice() throws Exception {
        String order = delivered(openShop("Doble " + UUID.randomUUID()), register(Role.CUSTOMER));
        when(gateway.send(any())).thenThrow(new IOException("se perdio la respuesta"));
        chain.processNext();
        when(gateway.alreadyRecorded(any())).thenReturn(true);

        assertThat(chain.processNext()).isTrue();

        assertThat(queued(order).getFirst().getStatus()).isEqualTo(ChainAnchor.Status.CONFIRMED);
    }

    @Test
    void aTransactionThatIsNeverMinedIsSentAgain() throws Exception {
        String order = delivered(openShop("Perdida " + UUID.randomUUID()), register(Role.CUSTOMER));
        when(gateway.send(any())).thenReturn("0x" + "b".repeat(64));
        when(gateway.result(any())).thenReturn(Optional.empty());
        chain.processNext();
        chain.processNext();
        assertThat(queued(order).getFirst().getStatus()).isEqualTo(ChainAnchor.Status.SENT);
        jdbc.update("update chain_anchors set updated_at = updated_at - interval '1 hour'");

        chain.processNext();

        assertThat(queued(order).getFirst().getStatus()).isEqualTo(ChainAnchor.Status.PENDING);
    }

    @Test
    void ratingsAndTheirModerationAreQueuedInOrder() throws Exception {
        Shop shop = openShop("Opinion " + UUID.randomUUID());
        Account customer = register(Role.CUSTOMER);
        String order = delivered(shop, customer);
        mvc.perform(postJson("/api/v1/orders/" + order + "/ratings",
                Map.of("target", "BUSINESS", "stars", 4, "comment", "Texto privado"))
                .header("Authorization", customer.bearer())).andExpect(status().isCreated());
        String rating = jdbc.queryForObject("select id::text from ratings where order_id = ?::uuid", String.class,
                order);
        Account admin = accountWithRole(Role.ADMIN);
        mvc.perform(postJson("/api/v1/admin/ratings/" + rating + "/hide", Map.of("reason", "Prueba de moderacion"))
                .header("Authorization", admin.bearer())).andExpect(status().isOk());

        List<ChainAnchor> list = queued(rating);
        assertThat(list).extracting(ChainAnchor::getKind)
                .containsExactly(ChainAnchor.Kind.RATING, ChainAnchor.Kind.RATING_VISIBILITY);
        assertThat(list.getFirst().getStars()).isEqualTo(4);
        assertThat(list.getLast().getCounted()).isFalse();
        assertThat(jdbc.queryForList("select * from chain_anchors").toString()).doesNotContain("Texto privado");
    }
}
