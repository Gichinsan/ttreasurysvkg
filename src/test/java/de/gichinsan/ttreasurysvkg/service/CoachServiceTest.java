package de.gichinsan.ttreasurysvkg.service;

import de.gichinsan.ttreasurysvkg.model.Coach;
import de.gichinsan.ttreasurysvkg.model.CoachTime;
import de.gichinsan.ttreasurysvkg.model.TrainType;
import de.gichinsan.ttreasurysvkg.repository.ICoachRepository;
import de.gichinsan.ttreasurysvkg.repository.ICoachTimeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyList;

@ExtendWith(MockitoExtension.class)
class CoachServiceTest {

    @Mock
    private ICoachRepository coachRepository;

    @Mock
    private ICoachTimeRepository coachTimeRepository;

    @InjectMocks
    private CoachService coachService;

    @Test
    void shouldUpdateOnlyTimeAndTrainingTypeForCoachTime() {
        Date trainDate = new Date();
        CoachTime coachTime = new CoachTime();
        coachTime.setId(5L);
        coachTime.setTrainDate(trainDate);
        coachTime.setStartTime(LocalTime.of(9, 0));
        coachTime.setEndTime(LocalTime.of(10, 0));
        coachTime.setTrainType(TrainType.Training);

        Coach coach = new Coach();
        coach.setCoachTimes(new ArrayList<>(List.of(coachTime)));
        when(coachRepository.findByIdWithCoachTimes(2L)).thenReturn(coach);

        CoachTime updatedCoachTime = new CoachTime();
        updatedCoachTime.setStartTime(LocalTime.of(10, 30));
        updatedCoachTime.setEndTime(LocalTime.of(11, 30));
        updatedCoachTime.setTrainType(TrainType.Turnier);

        coachService.updateCoachTime(2L, 5L, updatedCoachTime);

        assertEquals(LocalTime.of(10, 30), coachTime.getStartTime());
        assertEquals(LocalTime.of(11, 30), coachTime.getEndTime());
        assertEquals(TrainType.Turnier, coachTime.getTrainType());
        assertEquals(trainDate, coachTime.getTrainDate());
        verify(coachTimeRepository).save(coachTime);
    }

    @Test
    void shouldNotUpdateTimeBelongingToAnotherCoach() {
        CoachTime coachTime = new CoachTime();
        coachTime.setId(5L);
        Coach coach = new Coach();
        coach.setCoachTimes(List.of(coachTime));
        when(coachRepository.findByIdWithCoachTimes(2L)).thenReturn(coach);

        CoachTime updatedCoachTime = new CoachTime();
        updatedCoachTime.setStartTime(LocalTime.of(10, 30));
        updatedCoachTime.setEndTime(LocalTime.of(11, 30));
        updatedCoachTime.setTrainType(TrainType.Turnier);

        assertThrows(IllegalArgumentException.class,
                () -> coachService.updateCoachTime(2L, 99L, updatedCoachTime));
        verifyNoInteractions(coachTimeRepository);
    }

    @Test
    void shouldSkipExistingCoachTimesWhenImporting() {
        CoachTime existingTime = new CoachTime();
        existingTime.setTrainDate(Date.from(java.time.LocalDate.of(2026, 12, 10)
                .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
        existingTime.setStartTime(LocalTime.of(9, 0));
        existingTime.setEndTime(LocalTime.of(10, 0));
        existingTime.setTrainType(TrainType.Training);

        Coach coach = new Coach();
        coach.setCoachTimes(new ArrayList<>(List.of(existingTime)));
        when(coachRepository.findByIdWithCoachTimes(2L)).thenReturn(coach);

        CoachTime duplicate = new CoachTime();
        duplicate.setTrainDate(existingTime.getTrainDate());
        duplicate.setStartTime(existingTime.getStartTime());
        duplicate.setEndTime(existingTime.getEndTime());
        duplicate.setTrainType(existingTime.getTrainType());
        CoachTime newTime = new CoachTime();
        newTime.setTrainDate(Date.from(java.time.LocalDate.of(2026, 12, 11)
                .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
        newTime.setStartTime(LocalTime.of(9, 0));
        newTime.setEndTime(LocalTime.of(10, 0));
        newTime.setTrainType(TrainType.Training);

        int importedCount = coachService.importCoachTimes(2L, List.of(duplicate, newTime));

        assertEquals(1, importedCount);
        verify(coachTimeRepository).saveAll(anyList());
        assertEquals(2, coach.getCoachTimes().size());
    }
}
