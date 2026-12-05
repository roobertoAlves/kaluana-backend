package br.edu.ifsp.kaluana.review;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface DayReviewRepository extends JpaRepository<DayReview, UUID> {

    Optional<DayReview> findByUserIdAndReviewDate(UUID userId, LocalDate reviewDate);

    long countByUserIdAndReviewDateGreaterThanEqual(UUID userId, LocalDate since);

    long countByUserIdAndReviewDateBetween(UUID userId, LocalDate from, LocalDate to);

    @org.springframework.data.jpa.repository.Query("select coalesce(sum(r.movedTomorrow), 0) from DayReview r where r.userId = :userId and r.reviewDate between :from and :to")
    long sumMovedTomorrow(@org.springframework.data.repository.query.Param("userId") UUID userId, @org.springframework.data.repository.query.Param("from") LocalDate from, @org.springframework.data.repository.query.Param("to") LocalDate to);
}
