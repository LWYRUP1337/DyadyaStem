package com.dyadyastem.queue;

import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.dyadyastem.config.AppProperties;

import tools.jackson.databind.json.JsonMapper;

@Component
public class CeleryTaskQueue {

    public static final String PROCESS_AUDIO = "process_audio";

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final String queue;

    public CeleryTaskQueue(StringRedisTemplate redis, JsonMapper json, AppProperties properties) {
        this.redis = redis;
        this.json = json;
        this.queue = properties.queue().name();
    }

    public void processAudio(UUID projectId) {
        sendTask(PROCESS_AUDIO, projectId.toString());
    }

    public String sendTask(String task, Object... args) {
        String taskId = UUID.randomUUID().toString();
        redis.opsForList().leftPush(queue, json.writeValueAsString(message(task, taskId, List.of(args))));
        return taskId;
    }

    Map<String, Object> message(String task, String taskId, List<Object> args) {
        Map<String, Object> embed = new HashMap<>();
        embed.put("callbacks", null);
        embed.put("errbacks", null);
        embed.put("chain", null);
        embed.put("chord", null);
        byte[] body = json.writeValueAsBytes(Arrays.asList(args, Map.of(), embed));

        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put("lang", "py");
        headers.put("task", task);
        headers.put("id", taskId);
        headers.put("shadow", null);
        headers.put("eta", null);
        headers.put("expires", null);
        headers.put("group", null);
        headers.put("group_index", null);
        headers.put("retries", 0);
        headers.put("timelimit", Arrays.asList(null, null));
        headers.put("root_id", taskId);
        headers.put("parent_id", null);
        headers.put("argsrepr", argsRepr(args));
        headers.put("kwargsrepr", "{}");
        headers.put("origin", "backend");
        headers.put("ignore_result", false);

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("correlation_id", taskId);
        properties.put("reply_to", "");
        properties.put("delivery_mode", 2);
        properties.put("delivery_info", Map.of("exchange", "", "routing_key", queue));
        properties.put("priority", 0);
        properties.put("body_encoding", "base64");
        properties.put("delivery_tag", UUID.randomUUID().toString());

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("body", Base64.getEncoder().encodeToString(body));
        message.put("content-encoding", "utf-8");
        message.put("content-type", "application/json");
        message.put("headers", headers);
        message.put("properties", properties);
        return message;
    }

    private static String argsRepr(List<Object> args) {
        return args.stream()
                .map(a -> a instanceof String s ? "'" + s + "'" : String.valueOf(a))
                .collect(Collectors.joining(", ", "[", "]"));
    }
}
