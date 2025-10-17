package com.example.spal.repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 基于 Redis 的 ChatHistoryRepository 实现
 * 使用 Redis Set 数据结构存储会话ID，支持按业务类型分类管理
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisChatHistoryRepository implements ChatHistoryRepository {

    private final RedisTemplate<String, Object> redisTemplate;
    
    // Redis 键前缀
    private static final String CHAT_HISTORY_PREFIX = "chat:history:";
    
    // 默认过期时间：30天
    private static final Duration DEFAULT_EXPIRE_TIME = Duration.ofDays(30);

    @Override
    public void save(String type, String chatId) {
        if (type == null || chatId == null || type.trim().isEmpty() || chatId.trim().isEmpty()) {
            log.warn("Invalid parameters: type={}, chatId={}", type, chatId);
            return;
        }

        try {
            String key = getKey(type);
            
            // 使用 Redis Set 数据结构，自动去重
            redisTemplate.opsForSet().add(key, chatId);
            
            // 设置过期时间
            redisTemplate.expire(key, DEFAULT_EXPIRE_TIME);
            
            log.debug("Saved chatId {} for type: {}", chatId, type);
        } catch (Exception e) {
            log.error("Failed to save chatId {} for type: {}", chatId, type, e);
            throw new RuntimeException("Failed to save chat history", e);
        }
    }

    @Override
    public List<String> getChatIds(String type) {
        if (type == null || type.trim().isEmpty()) {
            log.warn("Invalid type parameter: {}", type);
            return List.of();
        }

        try {
            String key = getKey(type);
            
            // 获取 Set 中的所有成员
            Set<Object> chatIdSet = redisTemplate.opsForSet().members(key);
            
            if (chatIdSet == null || chatIdSet.isEmpty()) {
                log.debug("No chatIds found for type: {}", type);
                return List.of();
            }
            
            // 转换为 String 列表
            List<String> chatIds = chatIdSet.stream()
                    .map(Object::toString)
                    .collect(Collectors.toList());
            
            log.debug("Retrieved {} chatIds for type: {}", chatIds.size(), type);
            return chatIds;
        } catch (Exception e) {
            log.error("Failed to get chatIds for type: {}", type, e);
            return List.of();
        }
    }

    /**
     * 生成 Redis 键
     */
    private String getKey(String type) {
        return CHAT_HISTORY_PREFIX + type;
    }

    /**
     * 检查指定类型的会话是否存在
     */
    public boolean exists(String type, String chatId) {
        if (type == null || chatId == null) {
            return false;
        }

        try {
            String key = getKey(type);
            Boolean exists = redisTemplate.opsForSet().isMember(key, chatId);
            return exists != null && exists;
        } catch (Exception e) {
            log.error("Failed to check if chatId {} exists for type: {}", chatId, type, e);
            return false;
        }
    }

    /**
     * 删除指定类型的会话ID
     */
    public boolean remove(String type, String chatId) {
        if (type == null || chatId == null) {
            return false;
        }

        try {
            String key = getKey(type);
            Long removedCount = redisTemplate.opsForSet().remove(key, chatId);
            boolean removed = removedCount != null && removedCount > 0;
            
            if (removed) {
                log.debug("Removed chatId {} from type: {}", chatId, type);
            }
            
            return removed;
        } catch (Exception e) {
            log.error("Failed to remove chatId {} from type: {}", chatId, type, e);
            return false;
        }
    }

    /**
     * 获取指定类型的会话数量
     */
    public long getChatCount(String type) {
        if (type == null || type.trim().isEmpty()) {
            return 0;
        }

        try {
            String key = getKey(type);
            Long count = redisTemplate.opsForSet().size(key);
            return count != null ? count : 0;
        } catch (Exception e) {
            log.error("Failed to get chat count for type: {}", type, e);
            return 0;
        }
    }

    /**
     * 清除指定类型的所有会话
     */
    public void clear(String type) {
        if (type == null || type.trim().isEmpty()) {
            return;
        }

        try {
            String key = getKey(type);
            redisTemplate.delete(key);
            log.debug("Cleared all chatIds for type: {}", type);
        } catch (Exception e) {
            log.error("Failed to clear chatIds for type: {}", type, e);
            throw new RuntimeException("Failed to clear chat history", e);
        }
    }

    /**
     * 设置过期时间
     */
    public void setExpireTime(String type, Duration expireTime) {
        if (type == null || expireTime == null) {
            return;
        }

        try {
            String key = getKey(type);
            redisTemplate.expire(key, expireTime);
            log.debug("Set expire time {} for type: {}", expireTime, type);
        } catch (Exception e) {
            log.error("Failed to set expire time for type: {}", type, e);
        }
    }

    /**
     * 获取所有业务类型
     */
    public Set<String> getAllTypes() {
        try {
            Set<String> keys = redisTemplate.keys(CHAT_HISTORY_PREFIX + "*");
            if (keys == null || keys.isEmpty()) {
                return Set.of();
            }
            
            return keys.stream()
                    .map(key -> key.substring(CHAT_HISTORY_PREFIX.length()))
                    .collect(Collectors.toSet());
        } catch (Exception e) {
            log.error("Failed to get all types", e);
            return Set.of();
        }
    }
}
