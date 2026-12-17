package de.gichinsan.ttreasurysvkg.utils;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RoundRobinPlanner {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private RoundRobinPlanner() {
    }

    public static Plan create(String teamsText, String startTime, String endTime,
                              Integer matchMinutes, Integer pauseMinutes) {
        return create(teamsText, startTime, endTime, matchMinutes, pauseMinutes, Configuration.defaults());
    }

    public static Plan create(String teamsText, String startTime, String endTime,
                              Integer matchMinutes, Integer pauseMinutes, Configuration configuration) {
        List<String> teams = parseTeams(teamsText);
        if (teams.size() < 2) {
            throw new IllegalArgumentException("Mindestens zwei Teams sind erforderlich.");
        }
        if (matchMinutes == null || matchMinutes < 1 || pauseMinutes == null || pauseMinutes < 0) {
            throw new IllegalArgumentException("Spieldauer und Pause müssen gültige Minutenwerte sein.");
        }

        LocalTime start = parseTime(startTime, "Startzeit");
        LocalTime end = parseTime(endTime, "Endzeit");
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("Die Startzeit muss vor der Endzeit liegen.");
        }

        Configuration config = configuration == null ? Configuration.defaults() : configuration;
        int fieldCount = config.fieldCount == null
                ? Math.max(1, (teams.size() + 1) / 2)
                : config.fieldCount;
        if (fieldCount < 1) {
            throw new IllegalArgumentException("Die Feldanzahl muss mindestens 1 sein.");
        }
        int blockPauseMinutes = config.blockPauseMinutes == null ? 0 : config.blockPauseMinutes;
        if (blockPauseMinutes < 0) {
            throw new IllegalArgumentException("Die Blockpause darf nicht negativ sein.");
        }
        List<String> rotatingTeams = new ArrayList<>(teams);
        if (rotatingTeams.size() % 2 != 0) {
            rotatingTeams.add(null);
        }
        int roundCount = rotatingTeams.size() - 1;
        if (config.blockPauseAfterRound != null
                && (config.blockPauseAfterRound < 1 || config.blockPauseAfterRound > roundCount)) {
            throw new IllegalArgumentException("Die Runde für Blockpause liegt außerhalb des Turniers.");
        }

        List<Match> matches = new ArrayList<>();
        LocalTime roundStart = start;
        int pairsPerRound = rotatingTeams.size() / 2;
        Map<String, Integer> teamFieldUsage = new HashMap<>();
        Map<Integer, Integer> fieldUsage = new HashMap<>();

        for (int round = 0; round < rotatingTeams.size() - 1; round++) {
            List<Match> roundMatches = new ArrayList<>();
            for (int pair = 0; pair < pairsPerRound; pair++) {
                String teamOne = rotatingTeams.get(pair);
                String teamTwo = rotatingTeams.get(rotatingTeams.size() - 1 - pair);
                if (teamOne == null) {
                    matches.add(new Match(0, round + 1, roundStart, roundStart.plusMinutes(matchMinutes),
                            "Spielfrei", teamTwo, true, false));
                } else if (teamTwo == null) {
                    matches.add(new Match(0, round + 1, roundStart, roundStart.plusMinutes(matchMinutes),
                            "Spielfrei", teamOne, true, false));
                } else if (!Boolean.TRUE.equals(config.excludeOwnClub)
                        || !belongToSameClub(teamOne, teamTwo)) {
                    String[] ordered = applyHomeClub(teamOne, teamTwo, config.homeClub);
                    roundMatches.add(new Match(0, round + 1, roundStart, roundStart,
                            ordered[0], ordered[1], false, false));
                }
            }

            if (roundMatches.isEmpty()) {
                LocalTime roundEnd = roundStart.plusMinutes(matchMinutes);
                if (roundEnd.isAfter(end)) {
                    throw new IllegalArgumentException("Das Zeitfenster reicht nicht für alle Runden.");
                }
                roundStart = roundEnd.plusMinutes(pauseMinutes);
            } else {
                for (int firstMatch = 0; firstMatch < roundMatches.size(); firstMatch += fieldCount) {
                    LocalTime roundEnd = roundStart.plusMinutes(matchMinutes);
                    if (roundEnd.isAfter(end)) {
                        throw new IllegalArgumentException("Das Zeitfenster reicht nicht für alle Runden.");
                    }

                    List<Match> slotMatches = new ArrayList<>();
                    int slotEnd = Math.min(firstMatch + fieldCount, roundMatches.size());
                    for (int matchIndex = firstMatch; matchIndex < slotEnd; matchIndex++) {
                        Match match = roundMatches.get(matchIndex);
                        slotMatches.add(new Match(0, match.round(), roundStart, roundEnd,
                                match.teamOne(), match.teamTwo(), false, false));
                    }
                    assignBalancedFields(slotMatches, fieldCount, teamFieldUsage, fieldUsage);
                    matches.addAll(slotMatches);
                    roundStart = roundEnd.plusMinutes(pauseMinutes);
                }
            }

            String lastTeam = rotatingTeams.remove(rotatingTeams.size() - 1);
            rotatingTeams.add(1, lastTeam);

            if (config.blockPauseAfterRound != null
                    && round + 1 == config.blockPauseAfterRound
                    && blockPauseMinutes > 0) {
                if (roundStart.plusMinutes(blockPauseMinutes).isAfter(end)) {
                    throw new IllegalArgumentException("Das Zeitfenster reicht nicht für die Blockpause.");
                }
                matches.add(new Match(0, round + 1, roundStart,
                        roundStart.plusMinutes(blockPauseMinutes),
                        "Turnierpause", "", false, true));
                roundStart = roundStart.plusMinutes(blockPauseMinutes);
            }
        }
        return new Plan(matches);
    }

    private static String[] applyHomeClub(String teamOne, String teamTwo, String homeClub) {
        if (homeClub == null || homeClub.isBlank()) {
            return new String[]{teamOne, teamTwo};
        }
        String normalizedHomeClub = homeClub.trim().toLowerCase();
        if (teamOne.toLowerCase().contains(normalizedHomeClub)) {
            return new String[]{teamOne, teamTwo};
        }
        if (teamTwo.toLowerCase().contains(normalizedHomeClub)) {
            return new String[]{teamTwo, teamOne};
        }
        return new String[]{teamOne, teamTwo};
    }

    private static boolean belongToSameClub(String teamOne, String teamTwo) {
        return clubKey(teamOne).equals(clubKey(teamTwo));
    }

    private static String clubKey(String teamName) {
        String normalized = teamName == null ? "" : teamName.trim().toLowerCase();
        return normalized.substring(0, Math.min(8, normalized.length()));
    }

    private static void assignBalancedFields(List<Match> roundMatches, int fieldCount,
                                             Map<String, Integer> teamFieldUsage,
                                             Map<Integer, Integer> fieldUsage) {
        Set<Integer> usedFields = new HashSet<>();
        for (int index = 0; index < roundMatches.size(); index++) {
            Match match = roundMatches.get(index);
            int selectedField = 1;
            int selectedScore = Integer.MAX_VALUE;
            for (int field = 1; field <= fieldCount; field++) {
                if (usedFields.contains(field)) {
                    continue;
                }
                int teamOneUsage = teamFieldUsage.getOrDefault(match.teamOne(), 0);
                int teamTwoUsage = teamFieldUsage.getOrDefault(match.teamTwo(), 0);
                int fieldLoad = fieldUsage.getOrDefault(field, 0);
                int score = teamOneUsage + teamTwoUsage + fieldLoad;
                if (score < selectedScore) {
                    selectedScore = score;
                    selectedField = field;
                }
            }
            teamFieldUsage.merge(match.teamOne(), 1, Integer::sum);
            teamFieldUsage.merge(match.teamTwo(), 1, Integer::sum);
            fieldUsage.merge(selectedField, 1, Integer::sum);
            usedFields.add(selectedField);
            roundMatches.set(index, new Match(selectedField, match.round(), match.start(), match.end(),
                    match.teamOne(), match.teamTwo(), false, false));
        }
    }

    private static List<String> parseTeams(String teamsText) {
        if (teamsText == null) {
            return Collections.emptyList();
        }
        return teamsText.lines()
                .map(String::trim)
                .filter(team -> !team.isEmpty())
                .toList();
    }

    private static LocalTime parseTime(String value, String label) {
        try {
            return LocalTime.parse(value, TIME_FORMAT);
        } catch (DateTimeParseException | NullPointerException exception) {
            throw new IllegalArgumentException(label + " muss im Format HH:mm angegeben werden.");
        }
    }

    public record Configuration(Integer fieldCount, Boolean excludeOwnClub,
                                String homeClub, Integer blockPauseMinutes,
                                Integer blockPauseAfterRound) {
        public static Configuration defaults() {
            return new Configuration(null, false, null, 0, null);
        }
    }

    public record Match(int field, int round, LocalTime start, LocalTime end,
                        String teamOne, String teamTwo, boolean spielfrei, boolean blockPause) {
        public Match(int field, int round, LocalTime start, LocalTime end,
                     String teamOne, String teamTwo) {
            this(field, round, start, end, teamOne, teamTwo, false, false);
        }

        public String startText() {
            return start == null ? "" : TIME_FORMAT.format(start);
        }

        public String endText() {
            return end == null ? "" : TIME_FORMAT.format(end);
        }
    }

    public record Plan(List<Match> matches) {
        public Plan {
            matches = List.copyOf(matches);
        }

        public String toMarkdown() {
            StringBuilder markdown = new StringBuilder();
            markdown.append("# Turnierplan\n\n");
            markdown.append("| Feld | Runde | Startzeit | Endzeit | Vereinsname Team 1 | Vereinsname Team 2 | Ergebnis |\n");
            markdown.append("|---|---|---|---|---|---|---|\n");
            for (Match match : matches) {
                markdown.append("| ").append(match.field())
                        .append(" | ").append(match.round())
                        .append(" | ").append(match.startText())
                        .append(" | ").append(match.endText())
                        .append(" | ").append(match.teamOne())
                        .append(" | ").append(match.teamTwo())
                        .append(" |  |\n");
            }
            return markdown.toString();
        }
    }
}
