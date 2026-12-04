package com.barboya.safety;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface EmergencyContactRepository extends JpaRepository<EmergencyContact, UUID> {

    List<EmergencyContact> findByUserIdOrderByCreatedAt(UUID userId);

    List<EmergencyContact> findByUserIdInOrderByCreatedAt(Collection<UUID> userIds);

    boolean existsByUserIdAndPhone(UUID userId, String phone);

    @Modifying
    @Query("delete from EmergencyContact c where c.userId = :userId")
    void deleteByUser(@Param("userId") UUID userId);
}
