package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.WaterLogEntity;

import java.util.List;

public interface WaterLogRepository extends JpaRepository<WaterLogEntity, Long> {
    List<WaterLogEntity> findAllByUserIdAndDateIsoOrderByIdDesc(Long userId, String dateIso);
}
