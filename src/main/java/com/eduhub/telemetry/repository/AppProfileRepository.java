package com.eduhub.telemetry.repository;

import com.eduhub.telemetry.entity.AppProfile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppProfileRepository extends JpaRepository<AppProfile, Long> {}
