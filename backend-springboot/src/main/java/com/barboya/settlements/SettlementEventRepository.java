package com.barboya.settlements;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SettlementEventRepository extends JpaRepository<SettlementEvent, UUID> {
}
