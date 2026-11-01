package com.dyadyastem.service;

import java.util.UUID;

/** Проект создан и исходник загружен в Garage; публикуется внутри транзакции создания проекта. */
public record ProjectSubmittedEvent(UUID projectId, String sourceKey) {
}
