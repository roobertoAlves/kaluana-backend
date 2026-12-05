package br.edu.ifsp.kaluana.guardian;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuardianConsentRepository extends JpaRepository<GuardianConsent, UUID> {

    Optional<GuardianConsent> findByMinorIdAndGuardianIdAndRevokedAtIsNull(UUID minorId, UUID guardianId);

    /** Consentimento ativo de quem ainda tem vínculo ativo com o menor. */
    @Query("""
            select count(c) > 0 from GuardianConsent c
            where c.minorId = :minorId and c.revokedAt is null
              and exists (select 1 from ResponsibleLink l
                          where l.responsibleId = c.guardianId and l.primaryUserId = c.minorId)
            """)
    boolean hasValidConsent(@Param("minorId") UUID minorId);
}
