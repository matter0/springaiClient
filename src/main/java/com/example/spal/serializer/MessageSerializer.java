package com.example.spal.serializer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.MessageType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Message 序列化器
 * 用于将 Spring AI Message 对象序列化为 JSON 字符串，以便存储到 Redis 中
 */
@Slf4j
public class MessageSerializer {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 将 Message 列表序列化为 JSON 字符串
     */
    public static String serializeMessages(List<Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return "[]";
        }

        try {
            List<Map<String, Object>> serializedMessages = new ArrayList<>();
            
            for (Message message : messages) {
                Map<String, Object> messageMap = new HashMap<>();
                messageMap.put("type", message.getMessageType().name());
                messageMap.put("content", message.getText());
                

                
                // 添加元数据（如果有）
                if (message.getMetadata() != null && !message.getMetadata().isEmpty()) {
                    messageMap.put("metadata", message.getMetadata());
                }
                
                serializedMessages.add(messageMap);
            }
            
            return objectMapper.writeValueAsString(serializedMessages);
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize messages", e);
            return "[]";
        }
    }

    /**
     * 将 JSON 字符串反序列化为 Message 列表
     */
    @SuppressWarnings("unchecked")
    public static List<Message> deserializeMessages(String json) {
        if (json == null || json.trim().isEmpty() || "[]".equals(json.trim())) {
            return new ArrayList<>();
        }

        try {
            List<Map<String, Object>> messageMaps = objectMapper.readValue(json, List.class);
            List<Message> messages = new ArrayList<>();
            
            for (Map<String, Object> messageMap : messageMaps) {
                String type = (String) messageMap.get("type");
                String content = (String) messageMap.get("content");
                
                if (type == null || content == null) {
                    continue;
                }
                
                Message message = createMessage(type, content, messageMap);
                if (message != null) {
                    messages.add(message);
                }
            }
            
            return messages;
        } catch (Exception e) {
            log.error("Failed to deserialize messages from JSON: {}", json, e);
            return new ArrayList<>();
        }
    }

    /**
     * 根据类型创建相应的 Message 对象
     */
    private static Message createMessage(String type, String content, Map<String, Object> messageMap) {
        try {
            MessageType messageType = MessageType.valueOf(type);
            
            switch (messageType) {
                case USER:
                    return new UserMessage(content);
                case ASSISTANT:
                    return new AssistantMessage(content);
                case SYSTEM:
                    return new SystemMessage(content);
                default:
                    log.warn("Unknown message type: {}", type);
                    return null;
            }
        } catch (IllegalArgumentException e) {
            log.warn("Invalid message type: {}", type, e);
            return null;
        }
    }
}
