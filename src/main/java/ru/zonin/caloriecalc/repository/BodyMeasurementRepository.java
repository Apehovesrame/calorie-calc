package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.BodyMeasurementEntity;

import java.util.List;

public interface BodyMeasurementRepository extends JpaRepository<BodyMeasurementEntity, Long> {
    List<BodyMeasurementEntity> findAllByUserIdOrderByDateIsoDescIdDesc(Long userId);
}
