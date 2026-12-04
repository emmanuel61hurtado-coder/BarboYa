package com.barboya.blockchain;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChainAnchorRepository extends JpaRepository<ChainAnchor, UUID> {

    /** El siguiente por orden de llegada: una visibilidad nunca se adelanta a su calificacion. */
    Optional<ChainAnchor> findFirstByStatusInOrderBySequence(Collection<ChainAnchor.Status> statuses);

    long countByStatus(ChainAnchor.Status status);

    List<ChainAnchor> findByOrderBySequenceDesc(Pageable pageable);

    List<ChainAnchor> findBySubjectIdOrderBySequence(UUID subjectId);
}
