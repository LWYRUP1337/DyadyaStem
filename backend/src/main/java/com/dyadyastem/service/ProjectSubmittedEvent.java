package com.dyadyastem.service;

import java.util.UUID;

public record ProjectSubmittedEvent(UUID projectId, String sourceKey) {
}
