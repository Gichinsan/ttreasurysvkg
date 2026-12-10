package de.gichinsan.ttreasurysvkg.service;

import de.gichinsan.ttreasurysvkg.model.Coach;
import de.gichinsan.ttreasurysvkg.model.CoachTime;
import de.gichinsan.ttreasurysvkg.model.TrainType;
import de.gichinsan.ttreasurysvkg.repository.ICoachRepository;
import de.gichinsan.ttreasurysvkg.repository.ICoachTimeRepository;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
@Transactional
public class CoachService implements ICoachService {


    @Autowired
    private ICoachRepository iCoachRepository;

    @Autowired
    private ICoachTimeRepository coachTimeRepository;

    @Autowired
    private EntityManager entityManager;

    @Override
    @Transactional
    public List<Coach> getAllCoaches() {
        return iCoachRepository.findAllWithCoachTimes();
    }

    @Override
    @Transactional
    public List<Coach> findAllById(List<Long> ids) {
        return iCoachRepository.findAllById(ids);
    }

    @Override
    @Transactional
    public void save(Coach coach) {
        iCoachRepository.save(coach);
    }

    // Methode, um Coach mit CoachTimes zu laden
    @Transactional(readOnly = true)
    public Coach getCoachByIdWithCoachTimes(Long id) {
        return iCoachRepository.findByIdWithCoachTimes(id);
    }


    @Override
    public Coach getCoachById(Long id) {
        return iCoachRepository.findById(id).orElse(null);
    }

    @Override
    public void deleteById(Long id) {
        iCoachRepository.deleteById(id);
    }

    @Override
    @Transactional
    public void addCoachTime(Long coachId, CoachTime newCoachTime) {
        Coach coach = iCoachRepository.findByIdWithCoachTimes(coachId);
        if (coach != null) {
            if (newCoachTime.getId() != null) {
                Optional<CoachTime> existingCoachTime = coachTimeRepository.findById(newCoachTime.getId());
                if (existingCoachTime.isPresent()) {
                    newCoachTime = existingCoachTime.get();
                } else {
                    System.out.println("Warnung: CoachTime mit ID " + newCoachTime.getId() + " existiert nicht! Erstelle eine neue.");
                    newCoachTime.setId(null);
                }
            }

            newCoachTime.setCoach(coach);
            coach.addCoachTime(newCoachTime);

            coachTimeRepository.save(newCoachTime);
        } else {
            throw new RuntimeException("Coach not found");
        }
    }

    @Override
    public void updateCoachTime(Long coachId, Long timeId, CoachTime updatedCoachTime) {
        if (updatedCoachTime.getStartTime() == null
                || updatedCoachTime.getEndTime() == null
                || updatedCoachTime.getTrainType() == null) {
            throw new IllegalArgumentException("Startzeit, Endzeit und Trainingsart müssen angegeben werden");
        }

        Coach coach = iCoachRepository.findByIdWithCoachTimes(coachId);
        if (coach == null) {
            throw new IllegalArgumentException("Coach not found");
        }

        CoachTime coachTime = coach.getCoachTimes().stream()
                .filter(time -> time.getId().equals(timeId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("CoachTime not found"));

        coachTime.setStartTime(updatedCoachTime.getStartTime());
        coachTime.setEndTime(updatedCoachTime.getEndTime());
        coachTime.setTrainType(updatedCoachTime.getTrainType());
        coachTimeRepository.save(coachTime);
    }

    @Override
    public int importCoachTimes(Long coachId, List<CoachTime> importedCoachTimes) {
        Coach coach = iCoachRepository.findByIdWithCoachTimes(coachId);
        if (coach == null) {
            throw new IllegalArgumentException("Trainer nicht gefunden.");
        }

        Set<CoachTimeImportKey> existingTimes = new HashSet<>();
        for (CoachTime coachTime : coach.getCoachTimes()) {
            existingTimes.add(toImportKey(coachTime));
        }

        List<CoachTime> coachTimesToSave = new ArrayList<>();
        for (CoachTime coachTime : importedCoachTimes) {
            CoachTimeImportKey key = toImportKey(coachTime);
            if (existingTimes.add(key)) {
                coach.addCoachTime(coachTime);
                coachTimesToSave.add(coachTime);
            }
        }

        coachTimeRepository.saveAll(coachTimesToSave);
        return coachTimesToSave.size();
    }

    private CoachTimeImportKey toImportKey(CoachTime coachTime) {
        LocalDate trainDate = coachTime.getTrainDate() == null
                ? null
                : java.time.Instant.ofEpochMilli(coachTime.getTrainDate().getTime())
                        .atZone(ZoneId.systemDefault())
                        .toLocalDate();
        return new CoachTimeImportKey(trainDate, coachTime.getStartTime(), coachTime.getEndTime(), coachTime.getTrainType());
    }

    private record CoachTimeImportKey(LocalDate trainDate,
                                      LocalTime startTime,
                                      LocalTime endTime,
                                      TrainType trainType) {
    }

    @Override
    public void removeCoachTime(Long coachId, Long timeId) {
        Coach coach = iCoachRepository.findByIdWithCoachTimes(coachId);
        if (coach != null) {
            CoachTime timeToRemove = coach.getCoachTimes()
                    .stream()
                    .filter(time -> time.getId().equals(timeId))
                    .findFirst()
                    .orElseThrow(() -> new RuntimeException("CoachTime not found"));
            coach.removeCoachTime(timeToRemove);
            iCoachRepository.save(coach);
        }
    }

    @Override
    @Transactional
    public Coach getCoachWithTimes(Long coachId) {
        return iCoachRepository.findByIdWithCoachTimes(coachId);
    }


}
