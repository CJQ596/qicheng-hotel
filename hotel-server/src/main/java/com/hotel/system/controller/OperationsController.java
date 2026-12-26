package com.hotel.system.controller;

import com.hotel.system.annotation.RequiresPerm;
import com.hotel.system.common.R;
import com.hotel.system.service.OperationsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 管理端只读投影，写入仍由各业务服务处理。 */
@RestController
@RequestMapping("/admin/operations")
@RequiredArgsConstructor
public class OperationsController {
    private final OperationsService operations;

    @GetMapping("/overview")
    @RequiresPerm("order:manage")
    public R<Map<String, Object>> overview() {
        return R.success(operations.overview());
    }

    @GetMapping("/typeOptions")
    @RequiresPerm("room:manage")
    public R<List<Map<String, Object>>> typeOptions() {
        return R.success(operations.typeOptions());
    }

    @GetMapping("/rooms")
    @RequiresPerm("room:manage")
    public R<List<Map<String, Object>>> rooms() {
        return R.success(operations.rooms());
    }

    @GetMapping("/dispatch")
    @RequiresPerm("clean:task:manage")
    public R<Map<String, Object>> dispatch() {
        return R.success(operations.dispatch());
    }

    @GetMapping("/members")
    @RequiresPerm("system:points:manage")
    public R<List<Map<String, Object>>> members() {
        return R.success(operations.members());
    }

    @GetMapping("/accounts")
    @RequiresPerm("system:user:manage")
    public R<List<Map<String, Object>>> accounts(@RequestParam(defaultValue="") String search) {
        return R.success(operations.accounts(search));
    }
}
