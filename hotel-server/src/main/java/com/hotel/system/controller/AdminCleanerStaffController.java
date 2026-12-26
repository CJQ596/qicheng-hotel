package com.hotel.system.controller;

import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.dto.StaffRequest.*;
import com.hotel.system.service.CleanerStaffService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import static com.hotel.system.service.CleanerDirectory.STAFF;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/clean/staff")
public class AdminCleanerStaffController {
    private final CleanerStaffService staff;

    @PostMapping("/lookup")
    @RequiresPerm(STAFF)
    public R<?> lookup(@RequestBody Lookup dto) { return R.success(staff.lookup(dto.phone())); }

    @PostMapping("/page")
    @RequiresPerm(STAFF)
    public R<?> page(@RequestBody Search dto) { return R.success(staff.page(dto)); }

    @GetMapping("/{id}")
    @RequiresPerm(STAFF)
    public R<?> detail(@PathVariable long id) { return R.success(staff.detail(id)); }

    @GetMapping("/{id}/history")
    @RequiresPerm(STAFF)
    public R<?> history(@PathVariable long id,@RequestParam(defaultValue="1") int pageNum,
                        @RequestParam(defaultValue="10") int pageSize) {
        return R.success(staff.history(id,pageNum,pageSize));
    }

    @PostMapping("/hire")
    @RequiresPerm(STAFF)
    public R<?> hire(@RequestBody Hire dto) { return R.success(staff.hire(dto)); }

    @PutMapping("/{id}")
    @RequiresPerm(STAFF)
    public R<?> edit(@PathVariable long id,@RequestBody Edit dto) { return R.success(staff.edit(id,dto)); }

    @PostMapping("/{id}/leave")
    @RequiresPerm(STAFF)
    public R<?> leave(@PathVariable long id,@RequestBody Change dto) {
        return R.success(staff.change(id,dto.version(),false));
    }

    @PostMapping("/{id}/rehire")
    @RequiresPerm(STAFF)
    public R<?> rehire(@PathVariable long id,@RequestBody Change dto) {
        return R.success(staff.change(id,dto.version(),true));
    }
}
