package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.DiaryEntryEntity;

import java.util.List;

public interface DiaryEntryRepository extends JpaRepository<DiaryEntryEntity, Long> {

    List<DiaryEntryEntity> findAllByUserIdAndDateIsoOrderByMealTypeAscTimeHhMmAscIdAsc(
        Long userId,
        String dateIso
    );

    List<DiaryEntryEntity> findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescTimeHhMmDescIdDesc(
        Long userId,
        String startDateIso,
        String endDateIso
    );
}
