package de.gichinsan.ttreasurysvkg.controller;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.io.image.ImageData;
import com.itextpdf.io.image.ImageDataFactory;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.draw.SolidLine;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.element.*;
import com.itextpdf.layout.properties.TextAlignment;
import de.gichinsan.ttreasurysvkg.model.ClubManagerUser;
import de.gichinsan.ttreasurysvkg.model.Coach;
import de.gichinsan.ttreasurysvkg.model.AgeGroups;
import de.gichinsan.ttreasurysvkg.model.Team;
import de.gichinsan.ttreasurysvkg.model.Turnament;
import de.gichinsan.ttreasurysvkg.service.CoachService;
import de.gichinsan.ttreasurysvkg.service.TeamService;
import de.gichinsan.ttreasurysvkg.service.TurnamentService;
import de.gichinsan.ttreasurysvkg.utils.RoundRobinPlanner;
import de.gichinsan.ttreasurysvkg.utils.TurnamentPlanPdfGenerator;
import de.gichinsan.ttreasurysvkg.utils.TurnamentPlanSnapshotCodec;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

@Controller
public class TurnamentController extends BaseController {

    private static final Logger LOGGER = LoggerFactory.getLogger(TurnamentController.class);

    @Autowired
    private TeamService teamService;

    @Autowired
    private CoachService coachService;

    @Autowired
    private TurnamentService turnamentService;

    @Autowired
    private TurnamentPlanSnapshotCodec planSnapshotCodec;

    @GetMapping("/turnament")
    public String turnamentMain(Model model) {

        List<Turnament> turnametList = turnamentService.getAllTurnaments();
        model.addAttribute("turnamentList", turnametList);

        return "turnament";
    }

    @GetMapping("/turnament/create")
    public String createTurnament(Model model) {
        model.addAttribute("turnament", new Turnament());
        return "turnamentWizard";
    }

    @GetMapping("/turnament/plan")
    public String planTurnament(@RequestParam(required = false) Long id, Model model) {
        Turnament turnament = id == null
                ? new Turnament()
                : turnamentService.getTurnamentById(id).orElse(new Turnament());
        applyPlanDefaults(turnament);
        model.addAttribute("turnament", turnament);
        if (id != null && turnament.getId() != null) {
            try {
                RoundRobinPlanner.Plan plan = getStoredOrLegacyPlan(turnament);
                if (plan != null) {
                    model.addAttribute("planPreview", plan.matches());
                    model.addAttribute("planMarkdown", plan.toMarkdown());
                }
            } catch (IOException | IllegalArgumentException exception) {
                LOGGER.error("Gespeicherter Turnierplan konnte für Turnier {} nicht geladen werden.", id, exception);
                model.addAttribute("planError",
                        "Der gespeicherte Spielplan konnte nicht geladen werden. Bitte erstellen Sie den Plan erneut.");
            }
        }
        return "planturnament";
    }

    @PostMapping("/turnament/plan")
    public String generatePlan(@ModelAttribute Turnament submittedTurnament, Model model) {
        applyPlanDefaults(submittedTurnament);
        try {
            RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                    submittedTurnament.getPlanTeams(),
                    submittedTurnament.getPlanStartTime(),
                    submittedTurnament.getPlanEndTime(),
                    submittedTurnament.getPlanMatchMinutes(),
                    submittedTurnament.getPlanPauseMinutes(),
                    createPlanConfiguration(submittedTurnament));
            String planSnapshot = planSnapshotCodec.encode(plan);

            Turnament turnament = submittedTurnament.getId() == null
                    ? submittedTurnament
                    : turnamentService.getTurnamentById(submittedTurnament.getId()).orElse(submittedTurnament);
            copyPlanFields(submittedTurnament, turnament);
            turnament.setPlanSnapshot(planSnapshot);
            turnament = turnamentService.savePlan(turnament);

            model.addAttribute("turnament", turnament);
            model.addAttribute("planPreview", plan.matches());
            model.addAttribute("planMarkdown", plan.toMarkdown());
        } catch (IllegalArgumentException exception) {
            applyPlanDefaults(submittedTurnament);
            if (submittedTurnament.getId() != null) {
                turnamentService.getTurnamentById(submittedTurnament.getId())
                        .ifPresent(existing -> submittedTurnament.setPlanSnapshot(existing.getPlanSnapshot()));
            }
            model.addAttribute("turnament", submittedTurnament);
            model.addAttribute("planError", exception.getMessage());
            showSavedPlan(submittedTurnament, model);
        }
        return "planturnament";
    }

    @GetMapping("/turnament/plan/download")
    public ResponseEntity<byte[]> downloadPlan(@RequestParam Long id) {
        Optional<Turnament> turnamentOpt = turnamentService.getTurnamentById(id);
        if (turnamentOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Turnament turnament = turnamentOpt.get();
        RoundRobinPlanner.Plan plan;
        try {
            plan = getStoredOrLegacyPlan(turnament);
            if (plan == null) {
                return planPdfError(HttpStatus.NOT_FOUND, "Für dieses Turnier wurde noch kein Spielplan erstellt.");
            }
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.error("Turnierplan konnte für Turnier {} nicht geladen werden.", id, exception);
            return planPdfError(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Der gespeicherte Spielplan konnte nicht geladen werden.");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=turnierplan.md")
                .contentType(MediaType.parseMediaType("text/markdown"))
                .body(plan.toMarkdown().getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/turnament/plan/download/pdf")
    public ResponseEntity<byte[]> downloadPlanAsPdf(@RequestParam Long id,
                                                    @AuthenticationPrincipal UserDetails userDetails) {
        Optional<Turnament> turnamentOpt = turnamentService.getTurnamentById(id);
        if (turnamentOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Turnament turnament = turnamentOpt.get();
        RoundRobinPlanner.Plan plan;
        try {
            plan = getStoredOrLegacyPlan(turnament);
            if (plan == null) {
                return planPdfError(HttpStatus.NOT_FOUND, "Für dieses Turnier wurde noch kein Spielplan erstellt.");
            }
        } catch (IllegalArgumentException exception) {
            return planPdfError(HttpStatus.BAD_REQUEST, exception.getMessage());
        } catch (IOException exception) {
            LOGGER.error("Gespeicherter Turnierplan konnte für Turnier {} nicht geladen werden.", id, exception);
            return planPdfError(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Der gespeicherte Spielplan konnte nicht geladen werden.");
        }

        try {
            byte[] logo = loadPlanPdfLogo(userDetails);
            byte[] pdf = TurnamentPlanPdfGenerator.generate(plan, logo);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"turnierplan.pdf\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(pdf);
        } catch (IOException | com.itextpdf.io.exceptions.IOException
                 | com.itextpdf.kernel.exceptions.PdfException exception) {
            LOGGER.error("Turnierplan-PDF konnte für Turnier {} nicht erstellt werden.", id, exception);
            return planPdfError(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Das PDF konnte nicht erstellt werden. Bitte versuchen Sie es erneut oder wenden Sie sich an die Administration.");
        }
    }

    private byte[] loadPlanPdfLogo(UserDetails userDetails) throws IOException {
        ClubManagerUser user = getCurrentClubManagerUser(userDetails);
        if (user.getClubImage() != null
                && user.getClubImage().getPath() != null
                && !user.getClubImage().getPath().isBlank()) {
            return Files.readAllBytes(Path.of(user.getClubImage().getPath()));
        }

        try (InputStream logoStream = new ClassPathResource("static/img/green_2.png").getInputStream()) {
            return logoStream.readAllBytes();
        }
    }

    private ResponseEntity<byte[]> planPdfError(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .body(message.getBytes(StandardCharsets.UTF_8));
    }

    private RoundRobinPlanner.Plan getStoredOrLegacyPlan(Turnament turnament) throws IOException {
        if (turnament.getPlanSnapshot() != null && !turnament.getPlanSnapshot().isBlank()) {
            return planSnapshotCodec.decode(turnament.getPlanSnapshot());
        }
        if (turnament.getPlanTeams() == null || turnament.getPlanTeams().isBlank()) {
            return null;
        }
        return RoundRobinPlanner.create(
                turnament.getPlanTeams(), turnament.getPlanStartTime(), turnament.getPlanEndTime(),
                turnament.getPlanMatchMinutes(), turnament.getPlanPauseMinutes(),
                createPlanConfiguration(turnament));
    }

    private void showSavedPlan(Turnament turnament, Model model) {
        try {
            RoundRobinPlanner.Plan savedPlan = getStoredOrLegacyPlan(turnament);
            if (savedPlan != null) {
                model.addAttribute("planPreview", savedPlan.matches());
                model.addAttribute("planMarkdown", savedPlan.toMarkdown());
            }
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.error("Gespeicherter Turnierplan konnte für Turnier {} nicht erneut geladen werden.",
                    turnament.getId(), exception);
        }
    }

    private void copyPlanFields(Turnament source, Turnament target) {
        target.setPlanTeams(source.getPlanTeams());
        target.setPlanPauseMinutes(source.getPlanPauseMinutes());
        target.setPlanMatchMinutes(source.getPlanMatchMinutes());
        target.setPlanStartTime(source.getPlanStartTime());
        target.setPlanEndTime(source.getPlanEndTime());
        target.setPlanFieldCount(source.getPlanFieldCount());
        target.setPlanExcludeOwnClub(source.getPlanExcludeOwnClub());
        target.setPlanHomeClub(source.getPlanHomeClub());
        target.setPlanBlockPauseMinutes(source.getPlanBlockPauseMinutes());
        target.setPlanBlockPauseAfterRound(source.getPlanBlockPauseAfterRound());
    }

    private void applyPlanDefaults(Turnament turnament) {
        if (turnament.getAgeGroup() == null) {
            turnament.setAgeGroup(AgeGroups.pending);
        }
        if (turnament.getTuranmentDate() == null) {
            turnament.setTuranmentDate(new Date());
        }
        if (turnament.getPlanStartTime() == null) {
            turnament.setPlanStartTime("10:00");
        }
        if (turnament.getPlanEndTime() == null) {
            turnament.setPlanEndTime("18:00");
        }
        if (turnament.getPlanMatchMinutes() == null) {
            turnament.setPlanMatchMinutes(10);
        }
        if (turnament.getPlanPauseMinutes() == null) {
            turnament.setPlanPauseMinutes(2);
        }
        if (turnament.getPlanFieldCount() == null) {
            turnament.setPlanFieldCount(4);
        }
        if (turnament.getPlanExcludeOwnClub() == null) {
            turnament.setPlanExcludeOwnClub(false);
        }
        if (turnament.getPlanBlockPauseMinutes() == null) {
            turnament.setPlanBlockPauseMinutes(0);
        }
    }

    private RoundRobinPlanner.Configuration createPlanConfiguration(Turnament turnament) {
        return new RoundRobinPlanner.Configuration(
                turnament.getPlanFieldCount(),
                turnament.getPlanExcludeOwnClub(),
                turnament.getPlanHomeClub(),
                turnament.getPlanBlockPauseMinutes(),
                turnament.getPlanBlockPauseAfterRound());
    }

    @PostMapping("/tw2")
    public String goToStep2(@ModelAttribute Turnament turnament, HttpSession session) {
        Turnament turnamentForWizard = turnament;
        if (turnament.getId() != null) {
            turnamentForWizard = turnamentService.getTurnamentById(turnament.getId())
                    .orElse(turnament);
            turnamentForWizard.setClub(turnament.getClub());
            turnamentForWizard.setPlace(turnament.getPlace());
            turnamentForWizard.setTuranmentDate(turnament.getTuranmentDate());
            turnamentForWizard.setAgeGroup(turnament.getAgeGroup());
        }
        session.setAttribute("sturnament", turnamentForWizard);
        return "redirect:/turnamentWizard2";
    }

    @GetMapping("/turnamentWizard2")
    public String turnamentMain(Model model, HttpSession session) {
        Turnament turnament = (Turnament) session.getAttribute("sturnament");
        List<Team> teamMembers = teamService.getTeamMembersByAgeGroup(turnament.getAgeGroup());
        List<Coach> coaches = coachService.getAllCoaches();

        model.addAttribute("turnament", turnament);
        model.addAttribute("teamMembers", teamMembers);
        model.addAttribute("coaches", coaches);
        model.addAttribute("selectedPlayerIds", turnament.getPlayers().stream()
            .map(Team::getId)
            .toList());
        model.addAttribute("selectedCoachIds", turnament.getCoaches().stream()
            .map(Coach::getId)
            .toList());

        return "turnamentWizard2";
    }


    @PostMapping("/reviewKader")
    public String selectedKader(HttpSession session, @RequestParam(value = "selectedCoaches", required = false) List<Long> selectedCoachIds, @RequestParam(value = "selectedPlayers", required = false) List<Long> selectedPlayerIds) {

        if (selectedCoachIds != null) {
            session.setAttribute("selectedCoaches", selectedCoachIds);
        }

        if (selectedPlayerIds != null) {
            session.setAttribute("selectedPlayers", selectedPlayerIds);
        }

        return "redirect:/turnamentWizard3";
    }

    @GetMapping("/turnamentWizard3")
    public String reviewKader(Model model, HttpSession session) {
        Turnament turnament = (Turnament) session.getAttribute("sturnament");

        Object coachesObj = session.getAttribute("selectedCoaches");
        List<Long> selectedCoachesList = new ArrayList<>();
        if (coachesObj instanceof List<?>) {
            for (Object item : (List<?>) coachesObj) {
                if (item instanceof Long) {
                    selectedCoachesList.add((Long) item);
                }
            }
        }

        Object playersObj = session.getAttribute("selectedPlayers");
        List<Long> selectedPlayersList = new ArrayList<>();
        if (playersObj instanceof List<?>) {
            for (Object item : (List<?>) playersObj) {
                if (item instanceof Long) {
                    selectedPlayersList.add((Long) item);
                }
            }
        }

        List<Coach> selectedCoachList = coachService.findAllById(selectedCoachesList);
        List<Team> selectedPlayerList = teamService.findAllById(selectedPlayersList);


        String coachesString = selectedCoachList.stream()
                .map(coach -> coach.getFirstName() + " " + coach.getLastName())
                .collect(Collectors.joining(", "));

        String playersString = selectedPlayerList.stream()
                .map(player -> player.getFirstName() + " " + player.getLastName())
                .collect(Collectors.joining(", "));

        model.addAttribute("coachesString", coachesString);
        model.addAttribute("playersString", playersString);
        model.addAttribute("selectedCoaches", selectedCoachesList);
        model.addAttribute("selectedPlayers", selectedPlayersList);
        model.addAttribute("turnament", turnament);

        return "turnamentWizard3";
    }

    @PostMapping("/reviewAndSave")
    public String saveTurnamentKader(HttpSession session) {

        Object coachObject = session.getAttribute("selectedCoaches");
        Object playerObject = session.getAttribute("selectedPlayers");

        List<Long> selectedCoachesList = new ArrayList<>();
        List<Long> selectedPlayersList = new ArrayList<>();

        Turnament turnament = (Turnament) session.getAttribute("sturnament");

        if (coachObject instanceof List<?>) {
            selectedCoachesList = ((List<?>) coachObject).stream()
                    .filter(Long.class::isInstance)
                    .map(Long.class::cast)
                    .toList();
        }

        if (playerObject instanceof List<?>) {
            selectedPlayersList = ((List<?>) playerObject).stream()
                    .filter(Long.class::isInstance)
                    .map(Long.class::cast)
                    .toList();
        }

        if (turnament != null) {
            turnamentService.saveTurnament(turnament, selectedCoachesList, selectedPlayersList);
        }

        session.removeAttribute("sturnament");
        session.removeAttribute("selectedCoaches");
        session.removeAttribute("selectedPlayers");

        return "turnamentWizard4";
    }

    @GetMapping("/turnamentWizard4")
    public String turnamentWizard4() {
        return "turnamentWizard4";
    }


    @PostMapping("/backToStart")
    public String notePage() {
        return "redirect:/turnament";
    }

    @PostMapping("/turnament/remove")
    public String removeTurnament(@RequestParam Long id) {
        turnamentService.removeTurnament(id);
        return "redirect:/turnament";
    }

    @PostMapping("/backtotw2")
    public String backtoStep2(HttpSession session) {
        session.removeAttribute("selectedCoaches");
        session.removeAttribute("selectedPlayers");
        return "redirect:/turnamentWizard2";
    }

    @PostMapping("/turnament/edit")
    public String editTurnament(@RequestParam Long id, HttpSession session, Model model) {
        Optional<Turnament> turnamentOpt = turnamentService.getTurnamentById(id);

        if (turnamentOpt.isPresent()) {
            Turnament turnament = turnamentOpt.get();
            session.setAttribute("sturnament", turnament);
            model.addAttribute("turnament", turnament);
        } else {
            return "redirect:/turnament";
        }

        return "turnamentWizard";
    }

    @PostMapping("/turnament/export")
    public ResponseEntity<byte[]> exportTurnarment(@RequestParam Long id, @AuthenticationPrincipal UserDetails userDetails) throws IOException {
        ClubManagerUser user = getCurrentClubManagerUser(userDetails);
        Optional<Turnament> turnamentOpt = turnamentService.getTurnamentById(id);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfWriter writer = new PdfWriter(out);
        PdfDocument pdfDoc = new PdfDocument(writer);
        Document document = new Document(pdfDoc, PageSize.A4);
        document.setMargins(36, 36, 36, 36); // Standardränder setzen

        //PdfFont font = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        PdfFont boldFont = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);

        // Tabelle für Kopfbereich (Titel & Logo)
        Table headerTable = new Table(new float[]{3, 1}).useAllAvailableWidth();
        headerTable.setMarginBottom(20);

        // Titel links
        Cell titleCell = new Cell().add(new Paragraph("Turnierplan").setFont(boldFont).setFontSize(16))
                .setBorder(Border.NO_BORDER)
                .setTextAlignment(TextAlignment.LEFT);
        headerTable.addCell(titleCell);

        // Logo rechts
        if (user.getClubImage() != null) {
            String imagePath = user.getClubImage().getPath();
            ImageData imageData = ImageDataFactory.create(imagePath);
            Image logo = new Image(imageData);
            logo.scaleToFit(100, 50); // Größe anpassen
            Cell logoCell = new Cell().add(logo)
                    .setBorder(Border.NO_BORDER)
                    .setTextAlignment(TextAlignment.RIGHT);
            headerTable.addCell(logoCell);
        } else {
            headerTable.addCell(new Cell().setBorder(Border.NO_BORDER)); // Leere Zelle falls kein Logo
        }
        document.add(headerTable);

        if (turnamentOpt.isPresent()) {
            Turnament turnament = turnamentOpt.get();

            // Tabelle für Turnierinfos
            Table infoTable = new Table(new float[]{3, 5}).useAllAvailableWidth();
            infoTable.setMarginBottom(20);

            infoTable.addCell(new Cell().add(new Paragraph("Verein:").setFont(boldFont)).setBorder(Border.NO_BORDER));
            infoTable.addCell(new Cell().add(new Paragraph(turnament.getClub())).setBorder(Border.NO_BORDER));

            DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.DEFAULT, Locale.GERMAN);
            String date = dateFormat.format(turnament.getTuranmentDate());
            infoTable.addCell(new Cell().add(new Paragraph("Datum:").setFont(boldFont)).setBorder(Border.NO_BORDER));
            infoTable.addCell(new Cell().add(new Paragraph(date)).setBorder(Border.NO_BORDER));

            infoTable.addCell(new Cell().add(new Paragraph("Altersgruppe:").setFont(boldFont)).setBorder(Border.NO_BORDER));
            infoTable.addCell(new Cell().add(new Paragraph(String.valueOf(turnament.getAgeGroup()))).setBorder(Border.NO_BORDER));

            infoTable.addCell(new Cell().add(new Paragraph("Ort:").setFont(boldFont)).setBorder(Border.NO_BORDER));
            infoTable.addCell(new Cell().add(new Paragraph(turnament.getPlace())).setBorder(Border.NO_BORDER));

            document.add(infoTable);

            document.add(new LineSeparator(new SolidLine()));

            // Trainer Liste
            String coachNames = turnament.getCoaches().stream()
                    .map(coach -> coach.getFirstName() + " " + coach.getLastName())
                    .collect(Collectors.joining(", "));

            document.add(new Paragraph("Trainer:").setFont(boldFont).setMarginTop(10));
            document.add(new Paragraph(coachNames));

            // Spieler Liste als Aufzählung
            document.add(new Paragraph("Spieler:").setFont(boldFont).setMarginTop(10));

            com.itextpdf.layout.element.List playerList = new com.itextpdf.layout.element.List().setSymbolIndent(12).setListSymbol("•"); // Bullet-Point-Liste
            turnament.getPlayers().forEach(player ->
                    playerList.add(new ListItem(player.getFirstName() + " " + player.getLastName()))
            );
            document.add(playerList);

            if (turnament.getPlanTeams() != null && !turnament.getPlanTeams().isBlank()) {
                try {
                    RoundRobinPlanner.Plan plan = RoundRobinPlanner.create(
                            turnament.getPlanTeams(),
                            turnament.getPlanStartTime(),
                            turnament.getPlanEndTime(),
                            turnament.getPlanMatchMinutes(),
                            turnament.getPlanPauseMinutes(),
                            createPlanConfiguration(turnament));

                    document.add(new Paragraph("Spielplan").setFont(boldFont).setMarginTop(15));
                    Table planTable = new Table(new float[]{1, 1, 2, 2, 4, 4}).useAllAvailableWidth();
                    planTable.addHeaderCell("Feld");
                    planTable.addHeaderCell("Runde");
                    planTable.addHeaderCell("Start");
                    planTable.addHeaderCell("Ende");
                    planTable.addHeaderCell("Team 1");
                    planTable.addHeaderCell("Team 2");
                    for (RoundRobinPlanner.Match match : plan.matches()) {
                        planTable.addCell(match.field() == 0 ? "-" : String.valueOf(match.field()));
                        planTable.addCell(String.valueOf(match.round()));
                        planTable.addCell(match.startText());
                        planTable.addCell(match.endText());
                        planTable.addCell(match.teamOne());
                        planTable.addCell(match.teamTwo());
                    }
                    document.add(planTable);
                } catch (IllegalArgumentException exception) {
                    document.add(new Paragraph("Der Spielplan konnte nicht erstellt werden: "
                            + exception.getMessage()).setFont(boldFont).setMarginTop(15));
                }
            }
        }

        document.close();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment", "turnierplan.pdf");

        return ResponseEntity.ok()
                .headers(headers)
                .body(out.toByteArray());
    }

}
