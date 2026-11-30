package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.DailyNoteEntity;

import java.util.List;
import java.util.Optional;

public interface DailyNoteRepository extends JpaRepository<DailyNoteEntity, Long> {

    Optional<DailyNoteEntity> findByUserIdAndDateIso(Long userId, String dateIso);

    List<DailyNoteEntity> findAllByUserIdOrderByDateIsoDesc(Long userId);
}
