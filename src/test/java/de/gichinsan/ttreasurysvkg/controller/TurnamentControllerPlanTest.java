package de.gichinsan.ttreasurysvkg.controller;

import de.gichinsan.ttreasurysvkg.model.ClubManagerUser;
import de.gichinsan.ttreasurysvkg.model.Turnament;
import de.gichinsan.ttreasurysvkg.repository.UserRepository;
import de.gichinsan.ttreasurysvkg.service.CoachService;
import de.gichinsan.ttreasurysvkg.service.TeamService;
import de.gichinsan.ttreasurysvkg.service.TurnamentService;
import de.gichinsan.ttreasurysvkg.utils.RoundRobinPlanner;
import de.gichinsan.ttreasurysvkg.utils.TurnamentPlanSnapshotCodec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.MediaType;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.security.core.userdetails.UserDetails;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.Date;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TurnamentControllerPlanTest {

    @Mock
    private TeamService teamService;
    @Mock
    private CoachService coachService;
    @Mock
    private TurnamentService turnamentService;
    @Mock
    private TurnamentPlanSnapshotCodec planSnapshotCodec;
    @Mock
    private UserRepository userRepository;
    @Mock
    private UserDetails userDetails;

    @InjectMocks
    private TurnamentController controller;

    private RoundRobinPlanner.Plan savedPlan;
    private Turnament turnament;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "planSnapshotCodec", planSnapshotCodec);
        ReflectionTestUtils.setField(controller, "userRepository", userRepository);
        savedPlan = RoundRobinPlanner.create("Team A\nTeam B", "10:00", "11:00", 10, 2);
        turnament = new Turnament();
        turnament.setId(42L);
        turnament.setTuranmentDate(new Date());
        turnament.setPlanSnapshot("saved-snapshot");
        turnament.setPlanTeams("Team A\nTeam B");
        when(turnamentService.getTurnamentById(42L)).thenReturn(Optional.of(turnament));
    }

    @Test
    void displaysStoredPlanWhenOpeningExistingTurnament() throws IOException {
        when(planSnapshotCodec.decode("saved-snapshot")).thenReturn(savedPlan);
        ExtendedModelMap model = new ExtendedModelMap();

        assertEquals("planturnament", controller.planTurnament(42L, model));
        assertEquals(savedPlan.matches(), model.get("planPreview"));
    }

    @Test
    void markdownDownloadUsesStoredPlanSnapshot() throws IOException {
        when(planSnapshotCodec.decode("saved-snapshot")).thenReturn(savedPlan);
        var response = controller.downloadPlan(42L);

        assertEquals(MediaType.parseMediaType("text/markdown"), response.getHeaders().getContentType());
        assertArrayEquals(savedPlan.toMarkdown().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                response.getBody());
    }

    @Test
    void pdfDownloadUsesStoredPlanSnapshot() throws IOException {
        when(planSnapshotCodec.decode("saved-snapshot")).thenReturn(savedPlan);
        ClubManagerUser manager = new ClubManagerUser();
        manager.setUsername("manager");
        when(userDetails.getUsername()).thenReturn("manager");
        when(userRepository.findByUsername("manager")).thenReturn(Optional.of(manager));

        var response = controller.downloadPlanAsPdf(42L, userDetails);

        assertEquals(MediaType.APPLICATION_PDF, response.getHeaders().getContentType());
        assertTrue(new String(response.getBody(), 0, 4, java.nio.charset.StandardCharsets.US_ASCII)
                .equals("%PDF"));
    }

    @Test
    void invalidNewPlanDoesNotOverwriteExistingSnapshot() throws IOException {
        when(planSnapshotCodec.decode("saved-snapshot")).thenReturn(savedPlan);
        Turnament submitted = new Turnament();
        submitted.setId(42L);
        submitted.setTuranmentDate(new Date());
        submitted.setPlanTeams("Only one team");
        ExtendedModelMap model = new ExtendedModelMap();

        controller.generatePlan(submitted, model);

        assertEquals("saved-snapshot", submitted.getPlanSnapshot());
        assertEquals(savedPlan.matches(), model.get("planPreview"));
        verify(turnamentService, never()).savePlan(any(Turnament.class));
    }

    @Test
    void successfulPlanCreationPersistsItsSnapshot() {
        Turnament submitted = new Turnament();
        submitted.setId(42L);
        submitted.setTuranmentDate(new Date());
        submitted.setPlanTeams("Team A\nTeam B");
        when(planSnapshotCodec.encode(any(RoundRobinPlanner.Plan.class))).thenReturn("new-snapshot");
        when(turnamentService.savePlan(any(Turnament.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ExtendedModelMap model = new ExtendedModelMap();

        controller.generatePlan(submitted, model);

        assertEquals("new-snapshot", turnament.getPlanSnapshot());
        assertEquals(savedPlan.matches(), model.get("planPreview"));
        verify(turnamentService).savePlan(turnament);
    }
}
