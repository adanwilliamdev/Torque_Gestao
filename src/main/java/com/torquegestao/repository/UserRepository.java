package com.torquegestao.repository;

import com.torquegestao.domain.User;
import com.torquegestao.domain.Role;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findAllByOrderByNameAsc();

    long countByRoleAndActiveTrue(Role role);

    /**
     * Contas ativas com perfil MECHANIC que ainda não têm um perfil de mecânico vinculado (mais a
     * conta {@code currentUserId}, quando o mecânico em edição já está vinculada a ela).
     */
    @Query("""
            select u from User u
            where u.role = com.torquegestao.domain.Role.MECHANIC
              and u.active = true
              and (u.id = :currentUserId
                   or not exists (select m.id from Mechanic m where m.userId = u.id))
            order by u.name asc
            """)
    List<User> findLinkableMechanicUsers(@Param("currentUserId") UUID currentUserId);
}
