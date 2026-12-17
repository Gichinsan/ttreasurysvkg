package de.gichinsan.ttreasurysvkg.utils;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoundRobinPlannerTest {

    @Test
    void createsAllMatchesAndAdvancesRounds() {
        String teams = String.join("\n", List.of("Team 1", "Team 2", "Team 3", "Team 4",
                "Team 5", "Team 6", "Team 7", "Team 8"));

        RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(teams, "10:00", "12:00", 10, 2);

        assertEquals(28, plan.matches().size());
        assertEquals("10:00", plan.matches().get(0).startText());
        assertEquals("10:10", plan.matches().get(0).endText());
        assertEquals("10:12", plan.matches().get(4).startText());
        assertEquals(7, plan.matches().stream().map(RoundRobinPlanner.Match::round).distinct().count());
        Set<String> uniqueMatches = plan.matches().stream()
            .map(match -> List.of(match.teamOne(), match.teamTwo()).stream().sorted().collect(Collectors.joining(" - ")))
            .collect(Collectors.toSet());
        assertEquals(28, uniqueMatches.size());
    }

    @Test
    void rejectsAWindowThatCannotFitAllRounds() {
        assertThrows(IllegalArgumentException.class,
                () -> RoundRobinPlanner.create("Team 1\nTeam 2", "10:00", "10:05", 10, 2));
    }

    @Test
    void respectsFieldCountAndBalancesFields() {
        String teams = "Team 1\nTeam 2\nTeam 3\nTeam 4\nTeam 5\nTeam 6";

        RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                teams, "10:00", "12:00", 10, 2,
                new RoundRobinPlanner.Configuration(2, false, null, 0, null));

        assertTrue(plan.matches().stream()
                .filter(match -> !match.spielfrei() && !match.blockPause())
                .map(RoundRobinPlanner.Match::field)
                .noneMatch(field -> field > 2));
    }

    @Test
    void schedulesMatchesSequentiallyWhenOnlyOneFieldIsAvailable() {
        RoundRobinPlanner.Configuration configuration =
                new RoundRobinPlanner.Configuration(1, false, null, 0, null);

        RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                "Team 1\nTeam 2\nTeam 3\nTeam 4",
                "10:00", "11:10", 10, 2, configuration);

        assertEquals(List.of("10:00", "10:12", "10:24", "10:36", "10:48", "11:00"),
                plan.matches().stream().map(RoundRobinPlanner.Match::startText).toList());
        assertTrue(plan.matches().stream().allMatch(match -> match.field() == 1));
        assertThrows(IllegalArgumentException.class,
                () -> RoundRobinPlanner.create(
                        "Team 1\nTeam 2\nTeam 3\nTeam 4",
                        "10:00", "11:09", 10, 2, configuration));
    }

    @Test
    void excludesOwnClubMatches() {
        String teams = "SV Klein-Gerau A\nSV Klein-Gerau B\nGastverein C";

        RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                teams, "10:00", "12:00", 10, 2,
                new RoundRobinPlanner.Configuration(2, true, null, 0, null));

        assertTrue(plan.matches().stream()
                .filter(match -> !match.spielfrei() && !match.blockPause())
                .noneMatch(match -> match.teamOne().startsWith("SV Klein-Gerau")
                        && match.teamTwo().startsWith("SV Klein-Gerau")));
    }

    @Test
    void prefersConfiguredHomeClub() {
        RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                "Gastverein A\nSV Klein-Gerau",
                "10:00", "12:00", 10, 2,
                new RoundRobinPlanner.Configuration(1, false, "SV Klein-Gerau", 0, null));

        RoundRobinPlanner.Match match = plan.matches().get(0);
        assertEquals("SV Klein-Gerau", match.teamOne());
        assertEquals("Gastverein A", match.teamTwo());
    }

    @Test
    void createsSpielfreiAndBlockPause() {
        RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                "Team 1\nTeam 2\nTeam 3",
                "10:00", "12:00", 10, 2,
                new RoundRobinPlanner.Configuration(2, false, null, 15, 1));

        assertTrue(plan.matches().stream().anyMatch(RoundRobinPlanner.Match::spielfrei));
        assertTrue(plan.matches().stream().anyMatch(RoundRobinPlanner.Match::blockPause));
    }

    @Test
    void rejectsInvalidBlockPauseRound() {
        assertThrows(IllegalArgumentException.class,
                () -> RoundRobinPlanner.create(
                        "Team 1\nTeam 2",
                        "10:00", "12:00", 10, 2,
                        new RoundRobinPlanner.Configuration(1, false, null, 15, 5)));
    }
}