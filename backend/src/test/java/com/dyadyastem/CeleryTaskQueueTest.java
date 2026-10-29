package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.dyadyastem.queue.CeleryTaskQueue;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CeleryTaskQueueTest extends PostgresTest {

    @MockitoBean
    StringRedisTemplate redis;
    @Autowired
    CeleryTaskQueue queue;
    @Autowired
    JsonMapper json;

    @Test
    @SuppressWarnings("unchecked")
    void pushesCeleryProtocolV2Message() {
        ListOperations<String, String> list = mock(ListOperations.class);
        when(redis.opsForList()).thenReturn(list);

        String taskId = queue.sendTask(CeleryTaskQueue.PROCESS_AUDIO, "82039074-2be2-4a98-b29a-66189b926933");

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(list).leftPush(eq("celery"), payload.capture());
        JsonNode message = json.readTree(payload.getValue());

        assertThat(message.get("headers").get("task").asString()).isEqualTo("process_audio");
        assertThat(message.get("headers").get("id").asString()).isEqualTo(taskId);
        assertThat(message.get("properties").get("delivery_info").get("routing_key").asString()).isEqualTo("celery");
        assertThat(message.get("properties").get("body_encoding").asString()).isEqualTo("base64");

        List<Object> body = json.readValue(Base64.getDecoder().decode(message.get("body").asString()), List.class);
        assertThat(body).hasSize(3);
        assertThat(body.get(0)).isEqualTo(List.of("82039074-2be2-4a98-b29a-66189b926933"));
        assertThat(body.get(1)).isEqualTo(Map.of());
    }
}
