/*
 * 文件说明：站内通知服务：创建、未读统计、标记已读和通知列表。
 * 主要公开能力：notify、notifyAll、list、markRead、markAllRead。
 * 实现边界：本文件只负责自身业务或数据职责；跨模块流程由调用方 Service 编排。
 */

package com.recruit.service;

import com.recruit.domain.Notification;
import com.recruit.mapper.NotificationMapper;
import com.recruit.security.AuthUser;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class NotificationService {

    private final NotificationMapper notificationMapper;

    public NotificationService(NotificationMapper notificationMapper) {
        this.notificationMapper = notificationMapper;
    }

    // 方法说明：notify：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void notify(Long userId, String type, String title, String content, String link) {
        if (userId == null || title == null || title.isBlank()) {
            return;
        }
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setType(type == null ? "SYSTEM" : type);
        notification.setTitle(title.length() > 200 ? title.substring(0, 200) : title);
        notification.setContent(content == null ? null : (content.length() > 500 ? content.substring(0, 500) : content));
        notification.setLink(link == null ? null : (link.length() > 255 ? link.substring(0, 255) : link));
        notificationMapper.insertNotification(notification);
    }

    // 方法说明：notifyAll：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void notifyAll(Collection<Long> userIds, String type, String title, String content, String link) {
        if (userIds == null) {
            return;
        }
        userIds.stream().filter(Objects::nonNull).distinct()
                .forEach(userId -> notify(userId, type, title, content, link));
    }

    // 方法说明：list：读取或检索数据；具体过滤、分页和返回结构见方法实现。
    public Map<String, Object> list(AuthUser user) {
        List<Map<String, Object>> items = notificationMapper.listByUser(user.userId(), 100);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("unreadCount", notificationMapper.countUnread(user.userId()));
        return result;
    }

    // 方法说明：markRead：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void markRead(Long id, AuthUser user) {
        notificationMapper.markRead(id, user.userId(), LocalDateTime.now());
    }

    // 方法说明：markAllRead：执行该方法对应的业务处理；具体入参、校验和副作用见方法实现。
    public void markAllRead(AuthUser user) {
        notificationMapper.markAllRead(user.userId(), LocalDateTime.now());
    }
}
