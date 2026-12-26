package com.hotel.system.dto;

public final class StaffRequest {
    private StaffRequest() {}

    public interface Strict {
        @com.fasterxml.jackson.annotation.JsonAnySetter
        default void unknown(String field,Object value) {
            throw new IllegalArgumentException("请求含未支持的字段");
        }
    }
    public record Lookup(String phone) implements Strict {}
    public record Search(String name, String phone, String cleanerNo, Integer status, Integer pageNum, Integer pageSize) implements Strict {}
    public record Hire(Long userId, String phone, String name, String remark) implements Strict {}
    public record Edit(String name, String remark, Long version) implements Strict {}
    public record Change(Long version) implements Strict {}
}
