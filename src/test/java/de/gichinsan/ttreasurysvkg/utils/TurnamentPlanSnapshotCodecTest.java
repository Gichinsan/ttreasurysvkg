package de.gichinsan.ttreasurysvkg.utils;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TurnamentPlanSnapshotCodecTest {

    private final TurnamentPlanSnapshotCodec codec =
            new TurnamentPlanSnapshotCodec();

    @Test
    void roundTripsGamesByesAndBreaks() throws IOException {
        RoundRobinPlanner.Plan original = RoundRobinPlanner.create(
                "Team 1\nTeam 2\nTeam 3",
                "10:00", "12:00", 10, 2,
                new RoundRobinPlanner.Configuration(1, false, null, 15, 1));

        RoundRobinPlanner.Plan restored = codec.decode(codec.encode(original));

        assertEquals(original.matches(), restored.matches());
        assertEquals(original.toMarkdown(), restored.toMarkdown());
    }

    @Test
    void rejectsMalformedSnapshot() {
        assertThrows(IOException.class, () -> codec.decode("{invalid"));
    }
}
