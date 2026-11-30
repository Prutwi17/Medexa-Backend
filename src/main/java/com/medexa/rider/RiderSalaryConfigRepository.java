package com.medexa.rider;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RiderSalaryConfigRepository extends JpaRepository<RiderSalaryConfig, Long> {

    List<RiderSalaryConfig> findByRiderIdOrderByEffectiveFromDescIdDesc(Long riderId);

    Optional<RiderSalaryConfig> findTopByRiderIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
            Long riderId,
            LocalDate asOfDate);
}
