package br.edu.ifsp.kaluana.assistant;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiSuggestionRepository extends JpaRepository<AiSuggestion, UUID> {

    List<AiSuggestion> findByUserIdAndStatusOrderByCreatedAtAsc(UUID userId, AiSuggestion.Status status);

    long countByUserIdAndStatus(UUID userId, AiSuggestion.Status status);

    Optional<AiSuggestion> findByIdAndUserId(UUID id, UUID userId);

    /** Já existe algo que impede criar de novo: pendente, aceita, ou dispensada hoje. */
    @Query("""
            select count(s) > 0 from AiSuggestion s
            where s.userId = :userId and s.dedupeKey = :key
              and (s.status = br.edu.ifsp.kaluana.assistant.AiSuggestion.Status.PENDING
                   or s.status = br.edu.ifsp.kaluana.assistant.AiSuggestion.Status.ACCEPTED
                   or (s.status = br.edu.ifsp.kaluana.assistant.AiSuggestion.Status.DISMISSED and s.resolvedAt >= :startOfDay))
            """)
    boolean blocksCreation(@Param("userId") UUID userId, @Param("key") String key, @Param("startOfDay") OffsetDateTime startOfDay);
}
