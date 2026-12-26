package com.hotel.system.cleaner;

import com.hotel.system.service.CleanerStaffService;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CleanerStaffTest {
    @Test
    void employeeNumberPadsWithoutTruncating() {
        assertThat(CleanerStaffService.employeeNo(42)).isEqualTo("BJ000042");
        assertThat(CleanerStaffService.employeeNo(1000042)).isEqualTo("BJ1000042");
    }
}
