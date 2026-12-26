package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.PageQuery;
import com.hotel.system.dto.CleanTaskAssignDTO;
import com.hotel.system.dto.CleanTaskCreateDTO;
import com.hotel.system.dto.CleanTaskErrorDTO;
import com.hotel.system.entity.CleanTask;
import com.hotel.system.entity.Room;
import com.hotel.system.enums.CleanStatusEnum;
import com.hotel.system.enums.RoomStatusEnum;
import com.hotel.system.mapper.CleanTaskMapper;
import com.hotel.system.service.CleanTaskService;
import com.hotel.system.service.RoomService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.CleanTaskVO;
import com.hotel.system.booking.StayDates;
import com.hotel.system.service.CleanerDirectory;
import com.hotel.system.service.CleanerAuditService;
import com.hotel.system.dto.CleanTaskTransferDTO;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Collections;

import static com.hotel.system.enums.CleanStatusEnum.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
public class CleanTaskServiceImpl extends ServiceImpl<CleanTaskMapper, CleanTask> implements CleanTaskService {
    private final RoomService rooms;
    private final CleanerDirectory directory;
    private final CleanerAuditService audit;
    private final JdbcTemplate db;

    @Override
    public CleanTaskVO createTask(CleanTaskCreateDTO dto) {
        Room room = rooms.lambdaQuery().eq(Room::getId, dto.getRoomId()).last("FOR UPDATE").one();
        if (room == null) throw new BusinessException(404, "房间不存在");
        if (!List.of(RoomStatusEnum.FREE.getCode(), RoomStatusEnum.CLEANING.getCode()).contains(room.getStatus())) {
            throw new BusinessException(409, "在住或维修中的房间无法派工");
        }
        if (!lambdaQuery().eq(CleanTask::getRoomId, room.getId()).ne(CleanTask::getStatus, FINISHED.getCode())
                .last("LIMIT 1 FOR UPDATE").list().isEmpty()) {
            throw new BusinessException(409, "房间已有未完成任务");
        }
        room.setStatus(RoomStatusEnum.CLEANING.getCode());
        rooms.updateById(room);
        CleanTask task = new CleanTask();
        task.setRoomId(room.getId());
        task.setRoomNum(room.getRoomNum());
        task.setStatus(PENDING_ASSIGN.getCode());
        task.setCreateTime(LocalDateTime.now(StayDates.ZONE));
        task.setVersion(0L);
        save(task);
        return enrich(List.of(task)).get(0);
    }

    private void conflict() {
        throw new BusinessException(409, "任务已变化，请刷新");
    }

    // 第一次查询只定位房间，锁房后再锁任务并校验所有条件。
    private CleanTask lock(Long id, Long owner, int status, Long version, boolean own) {
        if (id == null || version == null || version < 0)
            throw new BusinessException(409, "请更新客户端并重新打开任务");
        var roomIds = db.queryForList("SELECT room_id FROM clean_task WHERE id=?",Long.class,id);
        if (roomIds.isEmpty()) throw new BusinessException(404,"任务不存在");
        Room room = rooms.lambdaQuery().eq(Room::getId,roomIds.get(0)).last("FOR UPDATE").one();
        // 任务更新走 JDBC。同一事务内再次锁定时也用 JDBC，避免复用 MyBatis 一级缓存的旧归属。
        var rows = db.query("SELECT * FROM clean_task WHERE id=? FOR UPDATE",
                new org.springframework.jdbc.core.BeanPropertyRowMapper<>(CleanTask.class),id);
        CleanTask task = rows.isEmpty() ? null : rows.get(0);
        if (task == null || (own && !Objects.equals(task.getCleanerId(),owner)))
            throw new BusinessException(404,"任务不存在或不属于你");
        if (!Objects.equals(task.getCleanerId(),owner) || !task.getVersion().equals(version)
                || task.getStatus()!=status) conflict();
        if (room==null || !room.getId().equals(task.getRoomId()) ||
                !RoomStatusEnum.CLEANING.getCode().equals(room.getStatus()))
            throw new BusinessException(409,"房态已变更，请联系前台");
        return task;
    }

    private CleanTask mine(Long id, CleanStatusEnum expected, Long version) {
        Long uid = UserContext.getUserId();
        directory.lockUsers(uid);
        directory.requireWorker();
        return lock(id,uid,expected.getCode(),version,true);
    }

    @Override
    public void assignTask(CleanTaskAssignDTO dto) {
        dispatch(dto.getTaskId(),null,dto.getCleanerId(),1,dto.getVersion(),"assign","分配保洁任务");
    }

    @Override
    public void reassignTask(CleanTaskAssignDTO dto) {
        if (dto.getFromUserId()==null || (Boolean.TRUE.equals(dto.getHandover())
                && dto.getFromUserId().equals(dto.getCleanerId())))
            throw new BusinessException("请核对原负责人及接收人");
        dispatch(dto.getTaskId(),dto.getFromUserId(),dto.getCleanerId(),5,dto.getVersion(),"reassign","重派异常任务");
    }

    @Override
    public void transfer(CleanTaskTransferDTO dto) {
        if (dto.expectedStatus()==null || !List.of(2,3).contains(dto.expectedStatus()) ||
                dto.fromUserId()==null || dto.fromUserId().equals(dto.toUserId()))
            throw new BusinessException("只能将待开始或进行中任务交给其他员工");
        if (dto.expectedStatus()==3 && !Boolean.TRUE.equals(dto.stopConfirmed()))
            throw new BusinessException("请先确认现场停工");
        dispatch(dto.taskId(),dto.fromUserId(),dto.toUserId(),dto.expectedStatus(),dto.version(),"transfer","交接保洁任务");
    }

    private void dispatch(Long id, Long from, Long to, int status, Long version, String action, String title) {
        if (from==null) directory.lockUsers(to);
        else directory.lockUsers(from,to);
        directory.require(CleanerDirectory.DISPATCH);
        if (!directory.eligible(to)) throw new BusinessException(409,"接收人已不可派工，请刷新");
        CleanTask task = lock(id,from,status,version,false);
        if (db.update("""
            UPDATE clean_task SET status=2,cleaner_id=?,assign_time=?,start_time=NULL,finish_time=NULL,version=version+1
            WHERE id=? AND version=? AND status=? AND cleaner_id <=> ?
            """,to,LocalDateTime.now(StayDates.ZONE),id,version,status,from)!=1) conflict();
        audit.dispatch(action,title,id,from,to,status,version+1,task.getStartTime());
    }

    @Override
    public void acceptTask(Long id,Long version) {
        CleanTask task = mine(id,ASSIGNED,version);
        if (db.update("""
            UPDATE clean_task SET status=3,start_time=?,version=version+1
            WHERE id=? AND version=? AND status=2 AND cleaner_id=?
            """,LocalDateTime.now(StayDates.ZONE),id,version,task.getCleanerId())!=1) conflict();
    }

    @Override
    public void reportError(CleanTaskErrorDTO dto) {
        CleanTask task = mine(dto.getTaskId(),IN_PROGRESS,dto.getVersion());
        String reason = dto.getErrorDesc();
        if (reason == null || reason.isBlank() || reason.strip().length()>255)
            throw new BusinessException("请填写 1 至 255 字的异常说明");
        if (db.update("""
            UPDATE clean_task SET status=5,error_desc=?,version=version+1
            WHERE id=? AND version=? AND status=3 AND cleaner_id=?
            """,reason.strip(),task.getId(),dto.getVersion(),task.getCleanerId())!=1) conflict();
    }

    @Override
    public void finishTask(Long id,Long version) {
        CleanTask task = mine(id,IN_PROGRESS,version);
        if (!rooms.lambdaUpdate().eq(Room::getId, task.getRoomId())
                .eq(Room::getStatus, RoomStatusEnum.CLEANING.getCode())
                .set(Room::getStatus, RoomStatusEnum.FREE.getCode()).update())
            throw new BusinessException(409,"房态已变更，请联系前台");
        if (db.update("""
            UPDATE clean_task SET status=4,finish_time=?,version=version+1
            WHERE id=? AND version=? AND status=3 AND cleaner_id=?
            """,LocalDateTime.now(StayDates.ZONE),id,version,task.getCleanerId())!=1) conflict();
    }

    @Override
    public Page<CleanTaskVO> myTasks(PageQuery query, Integer status) {
        Long user = UserContext.getUserId();
        if (user == null) throw new BusinessException(401, "请先登录");
        directory.requireWorker();
        return page(query, status, user, false);
    }

    @Override
    public Page<CleanTaskVO> page(PageQuery query, Integer status, Long cleanerId, boolean unfinished) {
        if (unfinished && status!=null && !List.of(2,3,5).contains(status))
            throw new BusinessException("请选择未完成状态");
        Page<CleanTask> tasks = lambdaQuery().eq(status != null, CleanTask::getStatus, status)
                .eq(cleanerId != null, CleanTask::getCleanerId, cleanerId)
                .in(unfinished,CleanTask::getStatus,List.of(2,3,5))
                .orderByDesc(CleanTask::getId).page(new Page<>(Math.max(1, query.getPageNum()),
                        Math.min(100, Math.max(1, query.getPageSize()))));
        Page<CleanTaskVO> result = new Page<>(tasks.getCurrent(), tasks.getSize(), tasks.getTotal());
        result.setRecords(enrich(tasks.getRecords()));
        return result;
    }

    private List<CleanTaskVO> enrich(List<CleanTask> tasks) {
        if (tasks.isEmpty()) return List.of();
        Map<Long,CleanTaskVO> views = new HashMap<>();
        tasks.forEach(task -> {
            CleanTaskVO view = new CleanTaskVO();
            BeanUtils.copyProperties(task, view);
            view.setStatusDesc(CleanStatusEnum.getDescByCode(task.getStatus()));
            views.put(task.getId(), view);
        });
        String placeholders = String.join(",", Collections.nCopies(tasks.size(), "?"));
        db.query("""
            SELECT c.id,r.floor,COALESCE(s.name,u.username),s.cleaner_no FROM clean_task c JOIN room r ON c.room_id=r.id
            LEFT JOIN user u ON u.id=c.cleaner_id LEFT JOIN cleaner s ON s.user_id=c.cleaner_id
            WHERE c.id IN (""" + placeholders + ")", rs -> {
                CleanTaskVO view = views.get(rs.getLong(1));
                view.setFloor(rs.getInt(2));
                view.setCleanerName(rs.getString(3));
                view.setCleanerNo(rs.getString(4));
            }, views.keySet().toArray());
        return tasks.stream().map(t -> views.get(t.getId())).toList();
    }
}
