package de.gichinsan.ttreasurysvkg.utils;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

@Component
public class TurnamentPlanSnapshotCodec {

    private static final String FORMAT_HEADER = "TURNAMENT-PLAN-1";
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    public String encode(RoundRobinPlanner.Plan plan) {
        StringBuilder snapshot = new StringBuilder(FORMAT_HEADER).append('\n');
        for (RoundRobinPlanner.Match match : plan.matches()) {
            snapshot.append(match.field()).append('\t')
                    .append(match.round()).append('\t')
                    .append(match.startText()).append('\t')
                    .append(match.endText()).append('\t')
                    .append(match.spielfrei()).append('\t')
                    .append(match.blockPause()).append('\t')
                    .append(encodeText(match.teamOne())).append('\t')
                    .append(encodeText(match.teamTwo())).append('\n');
        }
        return snapshot.toString();
    }

    public RoundRobinPlanner.Plan decode(String snapshot) throws IOException {
        if (snapshot == null) {
            throw new IOException("Der gespeicherte Spielplan fehlt.");
        }
        String[] lines = snapshot.split("\n", -1);
        if (lines.length < 2 || !FORMAT_HEADER.equals(lines[0]) || !lines[lines.length - 1].isEmpty()) {
            throw new IOException("Der gespeicherte Spielplan hat ein ungültiges Format.");
        }

        List<RoundRobinPlanner.Match> matches = new ArrayList<>();
        try {
            for (int line = 1; line < lines.length - 1; line++) {
                String[] fields = lines[line].split("\t", -1);
                if (fields.length != 8) {
                    throw new IllegalArgumentException("Ungültige Spielplandaten.");
                }
                matches.add(new RoundRobinPlanner.Match(
                        Integer.parseInt(fields[0]),
                        Integer.parseInt(fields[1]),
                        LocalTime.parse(fields[2]),
                        LocalTime.parse(fields[3]),
                        decodeText(fields[6]),
                        decodeText(fields[7]),
                        parseBoolean(fields[4]),
                        parseBoolean(fields[5])));
            }
        } catch (RuntimeException exception) {
            throw new IOException("Der gespeicherte Spielplan ist ungültig.", exception);
        }
        return new RoundRobinPlanner.Plan(matches);
    }

    private String encodeText(String value) {
        return ENCODER.encodeToString((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
    }

    private String decodeText(String value) {
        return new String(DECODER.decode(value), StandardCharsets.UTF_8);
    }

    private boolean parseBoolean(String value) {
        if ("true".equals(value)) {
            return true;
        }
        if ("false".equals(value)) {
            return false;
        }
        throw new IllegalArgumentException("Ungültiger Spielplanstatus.");
    }
}
