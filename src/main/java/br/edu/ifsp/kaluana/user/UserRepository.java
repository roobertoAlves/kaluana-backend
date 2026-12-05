package br.edu.ifsp.kaluana.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;


public interface UserRepository extends JpaRepository<User, UUID> {
    /** Consulta nativa de propósito: a conta excluída segura o e-mail até ser anonimizada. */
    @Query(value = "select count(*) > 0 from users where lower(email) = lower(:email)", nativeQuery = true)
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    Optional<User> findByEmailIgnoreCase(String email);
}
