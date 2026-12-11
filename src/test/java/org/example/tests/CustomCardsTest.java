package org.example.tests;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.example.core.registries.Registries;
import org.example.util.Identifier;
import org.junit.jupiter.api.Test;

public class CustomCardsTest {
    @Test
    public void testCustomCards() {
        Registries.load();

        assertNotNull(Registries.CARDS.getValue(Identifier.of("custom", "custom_bottomless_pockets")));
        assertNotNull(Registries.CARDS.getValue(Identifier.of("custom", "new_card")));
        assertNull(Registries.CARDS.getValue(Identifier.of("custom", "random_card")));
    }
}
