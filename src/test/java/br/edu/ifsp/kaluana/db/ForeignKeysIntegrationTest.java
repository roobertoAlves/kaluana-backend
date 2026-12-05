package br.edu.ifsp.kaluana.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import br.edu.ifsp.kaluana.support.PostgresIntegrationTest;

class ForeignKeysIntegrationTest extends PostgresIntegrationTest {

    @Test
    void nenhumaChaveEstrangeiraApagaEmCascata() {
        List<String> cascades = jdbc.queryForList(
                "SELECT constraint_name FROM information_schema.referential_constraints "
                        + "WHERE constraint_schema = current_schema() AND delete_rule = 'CASCADE'",
                String.class);

        assertThat(cascades).isEmpty();
    }
}
