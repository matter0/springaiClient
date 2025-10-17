package com.example.spal.memory;

import com.example.spal.serializer.MessageSerializer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 基于 Redis 的 ChatMemory 实现
 * 使用 Redis 存储聊天会话记忆，支持消息持久化和过期时间设置
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisChatMemory implements ChatMemory {

    private final RedisTemplate<String, Object> redisTemplate;
    
    // Redis 键前缀
    private static final String CHAT_MEMORY_PREFIX = "chat:memory:";
    
    // 默认过期时间：7天
    private static final Duration DEFAULT_EXPIRE_TIME = Duration.ofDays(7);

    @Override
    public void add(String conversationId, List<Message> messages) {
        if (conversationId == null || messages == null || messages.isEmpty()) {
            return;
        }

        try {
            String key = getKey(conversationId);
            
            // 获取现有的消息列表
            List<Message> existingMessages = get(conversationId);
            if (existingMessages == null) {
                existingMessages = new ArrayList<>();
            }
            
            // 添加新消息
            existingMessages.addAll(messages);
            
            // 序列化并保存到 Redis
            String serializedMessages = MessageSerializer.serializeMessages(existingMessages);
            redisTemplate.opsForValue().set(key, serializedMessages, DEFAULT_EXPIRE_TIME);
            
            log.debug("Added {} messages to conversation: {}", messages.size(), conversationId);
        } catch (Exception e) {
            log.error("Failed to add messages to conversation: {}", conversationId, e);
            throw new RuntimeException("Failed to add messages to chat memory", e);
        }
    }

    @Override
    public List<Message> get(String conversationId) {
        if (conversationId == null) {
            return new ArrayList<>();
        }

        try {
            String key = getKey(conversationId);
            String serializedMessages = (String) redisTemplate.opsForValue().get(key);
            
            if (serializedMessages == null) {
                log.debug("No messages found for conversation: {}", conversationId);
                return new ArrayList<>();
            }
            
            List<Message> messages = MessageSerializer.deserializeMessages(serializedMessages);
            log.debug("Retrieved {} messages for conversation: {}", messages.size(), conversationId);
            return messages;
        } catch (Exception e) {
            log.error("Failed to get messages for conversation: {}", conversationId, e);
            return new ArrayList<>();
        }
    }

    @Override
    public void clear(String conversationId) {
        if (conversationId == null) {
            return;
        }

        try {
            String key = getKey(conversationId);
            redisTemplate.delete(key);
            log.debug("Cleared messages for conversation: {}", conversationId);
        } catch (Exception e) {
            log.error("Failed to clear messages for conversation: {}", conversationId, e);
            throw new RuntimeException("Failed to clear chat memory", e);
        }
    }


    /**
     * 生成 Redis 键
     */
    private String getKey(String conversationId) {
        return CHAT_MEMORY_PREFIX + conversationId;
    }

    /**
     * 设置会话过期时间
     */
    public void setExpireTime(String conversationId, Duration expireTime) {
        if (conversationId == null || expireTime == null) {
            return;
        }

        try {
            String key = getKey(conversationId);
            redisTemplate.expire(key, expireTime);
            log.debug("Set expire time {} for conversation: {}", expireTime, conversationId);
        } catch (Exception e) {
            log.error("Failed to set expire time for conversation: {}", conversationId, e);
        }
    }

    /**
     * 检查会话是否存在
     */
    public boolean exists(String conversationId) {
        if (conversationId == null) {
            return false;
        }

        try {
            String key = getKey(conversationId);
            Boolean exists = redisTemplate.hasKey(key);
            return exists != null && exists;
        } catch (Exception e) {
            log.error("Failed to check if conversation exists: {}", conversationId, e);
            return false;
        }
    }

    /**
     * 获取会话中消息的数量
     */
    public long getMessageCount(String conversationId) {
        List<Message> messages = get(conversationId);
        return messages.size();
    }

    /**
     * 删除指定数量的最新消息
     */
    public void removeLastMessages(String conversationId, int count) {
        if (conversationId == null || count <= 0) {
            return;
        }

        try {
            String key = getKey(conversationId);
            List<Message> messages = get(conversationId);
            
            if (messages == null || messages.isEmpty()) {
                return;
            }
            
            // 删除最后 count 条消息
            int removeCount = Math.min(count, messages.size());
            for (int i = 0; i < removeCount; i++) {
                messages.remove(messages.size() - 1);
            }
            
            // 序列化并保存更新后的消息列表
            String serializedMessages = MessageSerializer.serializeMessages(messages);
            redisTemplate.opsForValue().set(key, serializedMessages, DEFAULT_EXPIRE_TIME);
            
            log.debug("Removed {} messages from conversation: {}", removeCount, conversationId);
        } catch (Exception e) {
            log.error("Failed to remove messages from conversation: {}", conversationId, e);
            throw new RuntimeException("Failed to remove messages from chat memory", e);
        }
    }
}
