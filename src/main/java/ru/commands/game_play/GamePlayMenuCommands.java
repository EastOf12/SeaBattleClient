package ru.commands.game_play;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.commands.Command;
import ru.service.WebSocketGameService;
import ru.service.dto.SessionMessage;

import java.util.List;
import java.util.Scanner;

@Component
@RequiredArgsConstructor
@Slf4j
public class GamePlayMenuCommands implements Command {

    private final Scanner scanner = new Scanner(System.in);
    private final WebSocketGameService webSocketGameService;

    // Контекст текущей игры
    private Long currentUserId;
    private Long currentSessionId;
    private boolean gameActive = false;

    @Override
    public void execute() {
        boolean exit = false;
        while (!exit) {
            showMenu();
            int choice = getMenuChoice();
            exit = handleChoice(choice);
        }
    }

    private void showMenu() {
        System.out.println("\n=== Меню игры ===");
        System.out.println("1. Расставить корабли");
        System.out.println("2. Сделать выстрел");
        System.out.println("0. Назад в главное меню");
        System.out.print("Выберите пункт: ");
    }

    private int getMenuChoice() {
        try {
            return Integer.parseInt(scanner.nextLine());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private boolean handleChoice(int choice) {
        switch (choice) {
            case 1 -> placeShips();
            case 2 -> {
                if (gameActive) {
                    shoot();
                } else {
                    System.out.println("⏳ Игра ещё не началась");
                }
            }
            case 0 -> {
                System.out.println("👋 Возврат в главное меню");
                return true;
            }
            default -> System.out.println("Неверный выбор. Попробуйте снова.");
        }
        return false;
    }

    private void placeShips() {
        try {
            System.out.println("🚢 Расстановка кораблей");

            Long userId = currentUserId != null ? currentUserId : promptForLong("Укажи id пользователя: ");
            Long sessionId = currentSessionId != null ? currentSessionId : promptForLong("Укажи id игры: ");

            if (userId == null || sessionId == null) return;

            this.currentUserId = userId;
            this.currentSessionId = sessionId;

            // Регистрируем обработчик фоновых событий
            webSocketGameService.onSessionEvent(this::handleBackgroundEvent);

            // Подписываемся на сессию
            webSocketGameService.subscribeToSession(sessionId);

            int[][] shipMap = generateTestShipMap();
            SessionMessage response = webSocketGameService.placeShips(sessionId, userId, shipMap, 60);
            handlePlaceShipsResponse(response);

        } catch (InterruptedException e) {
            log.error("Расстановка прервана", e);
            System.out.println("⚠️ Операция прервана");
            Thread.currentThread().interrupt();
        }
    }

    private void handlePlaceShipsResponse(SessionMessage response) {
        if (response == null) {
            System.out.println("⏰ Таймаут ответа от сервера");
            return;
        }
        switch (response.getSessionMessageType()) {
            case ALL_SHIPS_PLACED -> {
                System.out.println("🚢 Все корабли расставлены, можем начать игру!");
                gameActive = true;
            }
            case SHIPS_PLACED ->
                    System.out.println("✅ Ваши корабли приняты. Ждём соперника...");
            case ERROR ->
                    System.out.println("❌ Ошибка: " + response.getErrorMessage());
            default ->
                    log.debug("Неожиданный ответ: {}", response.getSessionMessageType());
        }
    }

    // Обработка фоновых событий в реальном времени
    private void handleBackgroundEvent(SessionMessage msg) {
        switch (msg.getSessionMessageType()) {
            case ALL_SHIPS_PLACED -> {
                System.out.println("\n🎮 СОПЕРНИК ГОТОВ! Игра начинается!");
                gameActive = true;
            }
            case HIT -> {
                System.out.println("\n💥 Соперник попал по вашему кораблю!");
                showUpdatedMap(msg);
            }
            case MISS -> {
                System.out.println("\n💨 Соперник промахнулся!");
                showUpdatedMap(msg);
                if (gameActive) {
                    System.out.println("🎯 Теперь ваш ход! (пункт 2)");
                }
            }
            case GAME_WON -> {
                System.out.println("\n🏆 " +
                        (msg.getUserId().equals(currentUserId) ? "ВЫ ПОБЕДИЛИ!" : "Вы проиграли..."));
                showUpdatedMap(msg);
                gameActive = false;

                if(webSocketGameService.isConnected()) {
                    webSocketGameService.disconnect();
                }
            }
            case ERROR ->
                    System.out.println("\n❌ Ошибка сервера: " + msg.getErrorMessage());
            default ->
                    log.debug("📨 Фоновое событие: {}", msg.getSessionMessageType());
        }
    }

    // Показать обновлённое поле из сообщения
    private void showUpdatedMap(SessionMessage msg) {
        if (msg.getShipMapUsers() != null && currentUserId != null) {
            List<List<Integer>> myMap = msg.getShipMapUsers().get(currentUserId);
            if (myMap != null) {
                System.out.println("🗺️ Обновлённое поле:");
                printMap(myMap);
            }
        }
    }

    // Производим выстрел
    private void shoot() {
        try {
            System.out.println("🎯 Сделать выстрел");

            Long userId = currentUserId != null ? currentUserId : promptForLong("Укажи id пользователя: ");
            Long sessionId = currentSessionId != null ? currentSessionId : promptForLong("Укажи id игры: ");

            if (userId == null || sessionId == null) return;

            this.currentUserId = userId;
            this.currentSessionId = sessionId;

            // Подписываемся на сессию, если еще не подписаны
            webSocketGameService.subscribeToSession(sessionId);

            // Вводим координаты
            System.out.print("Введите координаты выстрела (например, A5): ");
            String input = scanner.nextLine().trim().toUpperCase();
            List<Integer> coordinates = parseCoordinates(input);

            if (coordinates == null) {
                System.out.println("❌ Некорректные координаты. Формат: буква (A-J) + число (1-10)");
                return;
            }

            System.out.println("🎯 Выстрел по координатам [" + coordinates.get(0) + ", " + coordinates.get(1) + "]...");

            // Отправка и ожидание ответа
            SessionMessage response = webSocketGameService.shoot(sessionId, userId, coordinates, 30);
            handleShootResponse(response, userId);

        } catch (InterruptedException e) {
            log.error("Выстрел прерван", e);
            System.out.println("⚠️ Операция прервана");
            Thread.currentThread().interrupt();
        }
    }

    private void handleShootResponse(SessionMessage response, Long userId) {
        if (response == null) {
            System.out.println("⏰ Таймаут ответа от сервера");
            return;
        }

        switch (response.getSessionMessageType()) {
            case HIT -> {
                System.out.println("💥 Попадание! Вы можете выстрелить снова!");
                showUpdatedMap(response);
            }
            case MISS -> {
                System.out.println("💨 Промах. Ход переходит сопернику.");
                showUpdatedMap(response);
            }
            case GAME_WON -> {
                System.out.println("🏆 ПОБЕДА! Вы уничтожили все корабли соперника!");
                gameActive = false;

                showUpdatedMap(response);

                if(webSocketGameService.isConnected()) {
                    webSocketGameService.disconnect();
                }
            }
            case ERROR ->
                    System.out.println("❌ Ошибка: " + response.getErrorMessage());
            default ->
                    log.debug("Неожиданный тип ответа: {}", response.getSessionMessageType());
        }
    }

    //Вспомогательные методы
    private Long promptForLong(String prompt) {
        System.out.print(prompt);
        try {
            long value = scanner.nextLong();
            scanner.nextLine(); // очистка буфера
            return value;
        } catch (Exception e) {
            scanner.nextLine(); // очистка буфера при ошибке
            System.out.println("❌ Некорректный ввод");
            return null;
        }
    }

    private List<Integer> parseCoordinates(String input) {
        if (input == null || input.length() < 2) return null;
        try {
            char letter = input.charAt(0);           // A-J
            String numberStr = input.substring(1);   // 1-10

            int col = letter - 'A';
            int row = Integer.parseInt(numberStr) - 1;

            // Проверка границ поля 10×10
            if (row < 0 || row >= 10 || col < 0 || col >= 10) {
                return null;
            }

            return List.of(row, col);

        } catch (Exception e) {
            return null;
        }
    }

    private void printMap(List<List<Integer>> map) {
        // Заголовки столбцов
        System.out.print("   ");
        for (char c = 'A'; c < 'A' + 10; c++) {
            System.out.print(c + " ");
        }
        System.out.println();

        // Строки поля
        for (int i = 0; i < map.size(); i++) {
            System.out.printf("%2d ", i + 1);  // Номер строки
            for (int cell : map.get(i)) {
                System.out.print(getCellSymbol(cell) + " ");
            }
            System.out.println();
        }
    }

    private String getCellSymbol(int value) {
        return switch (value) {
            case 0 -> "·";  // Вода
            case 1 -> "■";  // Корабль
            case 2 -> "□";  // Корабль соперника
            case 3 -> "○";  // Промах
            case 8 -> "✗";  // Попадание
            default -> "?";
        };
    }

    private int[][] generateTestShipMap() {
        int[][] map = new int[10][10];

        //Корабли только в первой строке
        for (int i = 0; i < 4; i++) map[0][i] = 1;
        return map;
    }
}
