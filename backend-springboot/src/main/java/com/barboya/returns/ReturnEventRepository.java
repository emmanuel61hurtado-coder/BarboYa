package com.barboya.returns;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ReturnEventRepository extends JpaRepository<ReturnEvent, UUID> {

    List<ReturnEvent> findByReturnIdInOrderBySequence(Collection<UUID> returnIds);
}
