package com.hotel.system.controller;

import com.hotel.system.common.R;
import com.hotel.system.service.RoleService;
import com.hotel.system.util.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class CurrentPermissionsController {
    private final RoleService roles;

    @GetMapping("/api/me/permissions")
    public R<?> current() {
        Long id = UserContext.getUserId();
        return R.success(Map.of("userId",id,"permissions",roles.getUserPermKeys(id)));
    }
}
