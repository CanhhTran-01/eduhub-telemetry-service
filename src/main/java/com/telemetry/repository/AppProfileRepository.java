package com.telemetry.repository;

import com.telemetry.entity.AppProfile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppProfileRepository extends JpaRepository<AppProfile, Long> {}
