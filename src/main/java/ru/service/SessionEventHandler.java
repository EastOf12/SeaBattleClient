package ru.service;

import ru.service.dto.SessionMessage;

@FunctionalInterface
public interface SessionEventHandler {
    void onSessionEvent(SessionMessage message);
}
