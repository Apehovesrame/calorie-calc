package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.ActivityLogEntity;

import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLogEntity, Long> {

    List<ActivityLogEntity> findAllByUserIdAndDateIsoOrderByIdDesc(Long userId, String dateIso);

    List<ActivityLogEntity> findAllByUserIdAndDateIsoBetweenOrderByDateIsoDescIdDesc(
        Long userId,
        String startDateIso,
        String endDateIso
    );
}
