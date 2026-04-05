package ru.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompCommand;
import ru.service.dto.SearchMessage;
import ru.service.dto.SessionMessage;

import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;


@Component
@Slf4j
public class WebSocketGameService {

    @Value("${server.url:ws://localhost:8080/ws}")
    private String serverUrl;

    private WebSocketStompClient stompClient;
    private StompSession stompSession;

    // Отслеживаем подписанные сессии
    private final Set<Long> subscribedSessionIds = ConcurrentHashMap.newKeySet();

    // Ожидающие ответы запросы
    private final Map<String, PendingRequest> pendingRequests = new ConcurrentHashMap<>();

    // Интерфейс для вызова фоновых событий
    private SessionEventHandler sessionEventHandler;

    @PostConstruct
    public void init() {
        var webSocketClient = new StandardWebSocketClient();
        this.stompClient = new WebSocketStompClient(webSocketClient);
        var converter = new MappingJackson2MessageConverter();
        this.stompClient.setMessageConverter(converter);
    }

    // Внутренний класс для хранения состояния ожидающего запроса
    private static class PendingRequest {
        final CountDownLatch latch = new CountDownLatch(1);
        SessionMessage result;
        final SessionMessageType[] expectedTypes;

        PendingRequest(SessionMessageType... expectedTypes) {
            this.expectedTypes = expectedTypes;
        }

        boolean isExpectedType(SessionMessageType type) {
            for (SessionMessageType expected : expectedTypes) {
                if (expected == type) return true;
            }
            return false;
        }
    }

    // Регистрация обработчика фоновых событий (запускаем при старте игры)
    public void onSessionEvent(SessionEventHandler handler) {
        this.sessionEventHandler = handler;
    }

    // Подключение к серверу
    public void connect() throws InterruptedException {
        if (stompSession != null && stompSession.isConnected()) {
            return;
        }

        var connectionLatch = new CountDownLatch(1);

        stompClient.connect(serverUrl, new StompSessionHandlerAdapter() {
            @Override
            public void afterConnected(StompSession session, StompHeaders connectedHeaders) {
                stompSession = session;
                log.info("✅ Подключено к {}", serverUrl);
                connectionLatch.countDown();
            }

            @Override
            public void handleException(StompSession session, StompCommand command,
                                        StompHeaders headers, byte[] payload, Throwable exception) {
                log.error("❌ WebSocket ошибка: {}", exception.getMessage());
                connectionLatch.countDown();
            }
        });

        if (!connectionLatch.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("❌ Не удалось подключиться к серверу за 5 сек");
        }
    }

    // Подписка на события сессии (вызывать после поиска игры)
    public void subscribeToSession(Long sessionId) throws InterruptedException {
        if (!subscribedSessionIds.add(sessionId)) {
            log.debug("Уже подписаны на сессию {}", sessionId);
            return;
        }

        if (stompSession == null || !stompSession.isConnected()) {
            connect();
        }

        stompSession.subscribe("/topic/public", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return SessionMessage.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                SessionMessage msg = (SessionMessage) payload;

                // Фильтруем по сессии
                if (msg.getSessionId() == null || !msg.getSessionId().equals(sessionId)) {
                    return;
                }

                // Пробуем доставить в ожидающий запрос
                PendingRequest pending = findPendingRequest(msg);
                if (pending != null) {
                    pending.result = msg;
                    pending.latch.countDown();
                    log.debug("📨 Доставлено в запрос: {}", msg.getSessionMessageType());
                    return;
                }

                // Если нет ожидающего запроса — фоновое событие
                if (sessionEventHandler != null) {
                    try {
                        sessionEventHandler.onSessionEvent(msg);
                    } catch (Exception e) {
                        log.error("Ошибка в обработчике событий", e);
                    }
                } else {
                    log.debug("📨 Фоновое сообщение без обработчика: {}", msg.getSessionMessageType());
                }
            }
        });

        log.info("📡 Подписан на сессию {}", sessionId);
    }

    // Поиск подходящего ожидающего запроса
    private PendingRequest findPendingRequest(SessionMessage msg) {
        for (PendingRequest pending : pendingRequests.values()) {
            if (pending.isExpectedType(msg.getSessionMessageType())) {
                return pending;
            }
        }
        return null;
    }

    // Вспомогательный метод для синхронного ожидания ответа
    private SessionMessage waitForResponse(PendingRequest pending, long timeoutSeconds) throws InterruptedException {
        boolean received = pending.latch.await(timeoutSeconds, TimeUnit.SECONDS);
        return received ? pending.result : null;
    }

    // Встаем в поиск игры
    public SearchMessage searchGame(Long userId, long timeoutSeconds) throws InterruptedException {
        if (stompSession == null || !stompSession.isConnected()) {
            connect();
        }

        var resultLatch = new CountDownLatch(1);
        final SearchMessage[] result = new SearchMessage[1];

        stompSession.subscribe("/topic/public", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return SearchMessage.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                SearchMessage msg = (SearchMessage) payload;

                if (msg.getMessageType() == MessageType.GAME_FOUND) {
                    result[0] = msg;
                    resultLatch.countDown();
                    log.info("🎮 Игра найдена: {}", msg);
                } else if (msg.getMessageType() == MessageType.SEARCH) {
                    System.out.println("⏳ Вы в очереди поиска... Ожидаем соперника");
                    log.info("📋 Пользователь {} в очереди поиска", userId);
                }
            }
        });

        stompSession.send("/app/add/search", userId);
        log.info("🔍 Запрос на поиск отправлен для userId={}", userId);

        boolean found = resultLatch.await(timeoutSeconds, TimeUnit.SECONDS);
        return found && result[0] != null ? result[0] : null;
    }

    // Расставить корабли
    public SessionMessage placeShips(Long sessionId, Long userId, int[][] mapMatrix, long timeoutSeconds)
            throws InterruptedException {

        subscribeToSession(sessionId);

        String requestId = UUID.randomUUID().toString();
        PendingRequest pending = new PendingRequest(
                SessionMessageType.SHIPS_PLACED,
                SessionMessageType.ALL_SHIPS_PLACED,
                SessionMessageType.ERROR
        );
        pendingRequests.put(requestId, pending);

        try {
            stompSession.send("/app/place/ships", Map.of(
                    "sessionId", sessionId,
                    "userId", userId,
                    "mapMatrix", mapMatrix
            ));
            log.info("🚢 Запрос на расстановку отправлен: sessionId={}, userId={}", sessionId, userId);
            return waitForResponse(pending, timeoutSeconds);
        } finally {
            pendingRequests.remove(requestId);
        }
    }

    // Сделать выстрел
    public SessionMessage shoot(Long sessionId, Long userId, List<Integer> coordinates, long timeoutSeconds)
            throws InterruptedException {

        subscribeToSession(sessionId);

        String requestId = UUID.randomUUID().toString();
        PendingRequest pending = new PendingRequest(
                SessionMessageType.HIT,
                SessionMessageType.MISS,
                SessionMessageType.ERROR,
                SessionMessageType.GAME_WON
        );
        pendingRequests.put(requestId, pending);

        try {
            stompSession.send("/app/shoot", Map.of(
                    "sessionId", sessionId,
                    "userId", userId,
                    "shotCoordinates", coordinates
            ));
            log.info("🎯 Выстрел отправлен: sessionId={}, userId={}, coords={}",
                    sessionId, userId, coordinates);
            return waitForResponse(pending, timeoutSeconds);
        } finally {
            pendingRequests.remove(requestId);
        }
    }

    public void unsubscribeFromSession(Long sessionId) {
        subscribedSessionIds.remove(sessionId);
        log.info("🔕 Логически отписан от сессии {}", sessionId);
    }

    public void disconnect() {
        pendingRequests.clear();
        subscribedSessionIds.clear();
        if (stompSession != null && stompSession.isConnected()) {
            stompSession.disconnect();
            log.info("🔌 Отключено от сервера");
        }
    }

    public boolean isConnected() {
        return stompSession != null && stompSession.isConnected();
    }
}