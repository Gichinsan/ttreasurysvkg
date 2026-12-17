package de.gichinsan.ttreasurysvkg;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import de.gichinsan.ttreasurysvkg.model.Turnament;
import de.gichinsan.ttreasurysvkg.model.AgeGroups;
import de.gichinsan.ttreasurysvkg.repository.ITurnamentRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class TtreasurysvkgApplicationTests {

	@Autowired
	private ITurnamentRepository turnamentRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	void contextLoads() {
	}

	@Test
	@Transactional
	void persistsLongPlanSnapshotWithTurnament() {
		String snapshot = "plan-entry-".repeat(500);
		Turnament turnament = new Turnament();
		turnament.setTuranmentDate(new Date());
		turnament.setAgeGroup(AgeGroups.pending);
		turnament.setPlanSnapshot(snapshot);

		Turnament saved = turnamentRepository.saveAndFlush(turnament);
		entityManager.clear();

		assertEquals(snapshot, turnamentRepository.findById(saved.getId()).orElseThrow().getPlanSnapshot());
	}

}
