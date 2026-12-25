package com.hotel.system.aspect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.hotel.system.annotation.LogRecord;
import com.hotel.system.entity.SysLog;
import com.hotel.system.entity.User;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.task.SysLogConsumer;
import com.hotel.system.util.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LogAspect {

    private final UserMapper userMapper;
    private final ObjectMapper json;

    @Pointcut("@annotation(com.hotel.system.annotation.LogRecord)")
    public void logPointCut() {}

    @Around("logPointCut()")
    public Object around(ProceedingJoinPoint point) throws Throwable {
        long beginTime = System.currentTimeMillis();
        Object result = point.proceed();
        long costTime = System.currentTimeMillis() - beginTime;

        try {
            buildAndEnqueue(point, costTime);
        } catch (Exception e) {
            log.error("日志入队失败", e);
        }

        return result;
    }

    private void buildAndEnqueue(ProceedingJoinPoint joinPoint, long costTime) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        SysLog sysLog = new SysLog();

        LogRecord logRecord = method.getAnnotation(LogRecord.class);
        if (logRecord != null) {
            sysLog.setOperation(logRecord.value());
        }

        String className = joinPoint.getTarget().getClass().getName();
        String methodName = signature.getName();
        sysLog.setMethod(className + "." + methodName);

        // 仅记录数值标识，不持久化请求正文、证件、令牌或异常描述。
        ArrayNode params = json.createArrayNode();
        for (Object arg : joinPoint.getArgs()) {
            if (arg instanceof Long id) {
                params.add(id);
            } else if (arg != null && arg.getClass().getPackageName().equals("com.hotel.system.dto")) {
                JsonNode dto = json.valueToTree(arg);
                var ids = json.createObjectNode();
                dto.fields().forEachRemaining(field -> {
                    String key = field.getKey();
                    if (("id".equals(key) || key.endsWith("Id")) && field.getValue().isIntegralNumber()) {
                        ids.set(key, field.getValue());
                    }
                });
                if (!ids.isEmpty()) params.add(ids);
            }
        }
        sysLog.setParams(params.toString());

        sysLog.setExecutionTime(costTime);
        sysLog.setCreateTime(LocalDateTime.now());

        RequestAttributes requestAttributes = RequestContextHolder.getRequestAttributes();
        if (requestAttributes instanceof ServletRequestAttributes attr) {
            HttpServletRequest request = attr.getRequest();
            sysLog.setIp(getIpAddr(request));
        }

        Long userId = UserContext.getUserId();
        if (userId != null) {
            sysLog.setUserId(userId);
            User user = userMapper.selectById(userId);
            if (user != null) {
                sysLog.setUsername(user.getUsername());
            }
        }

        // 发送到内存队列，异步批量消费
        if (!SysLogConsumer.LOG_QUEUE.offer(sysLog)) {
            log.warn("日志队列已满，丢弃一条日志: {}", sysLog.getOperation());
        }
    }

    private String getIpAddr(HttpServletRequest request) {
        String ip = request.getHeader("x-forwarded-for");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }
}
