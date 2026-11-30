package ru.zonin.caloriecalc.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.zonin.caloriecalc.domain.entity.FastingSessionEntity;

import java.util.Optional;

public interface FastingSessionRepository extends JpaRepository<FastingSessionEntity, Long> {

    Optional<FastingSessionEntity> findByUserId(Long userId);
}
