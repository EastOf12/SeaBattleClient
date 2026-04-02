package ru.commands;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.commands.game_play.GamePlayMenuCommands;
import ru.commands.user.UserMenuCommand;
import ru.service.MessageType;
import ru.service.WebSocketGameService;
import ru.service.dto.SearchMessage;

import java.util.Scanner;

@Component
@AllArgsConstructor
@Slf4j
public class MainMenuCommand implements Command {
    private final Scanner scanner;
    private final UserMenuCommand userMenuCommand;
    private final GamePlayMenuCommands gamePlayMenuCommands;
    private final ExitCommand exitCommand;
    private final WebSocketGameService webSocketGameService;

    @Override
    public void execute() {
        boolean exit = false;
        int choice;

        while (!exit) {
            showMenu();
            choice = getMenuChoice();
            exit = handleChoice(choice);
        }
    }

    private void showMenu() {
        System.out.println("\n=== Главное меню ===");
        System.out.println("1. Управление пользователем");
        System.out.println("2. Найти игру");
        System.out.println("0. Выход");
        System.out.print("Выберите пункт: ");
    }

    private boolean handleChoice(int choice) {
        switch (choice) {
            case 1 -> userMenuCommand.execute();
            case 2 -> {
                System.out.println("🔍 Поиск игры...");
                try {
                    // Ждём игру максимум 60 секунд
                    System.out.println("Укажи id пользователя, который ищет игру"); //Тут по идее получать можно как-нибудь а не вписывать ручками
                    Long id = scanner.nextLong();
                    SearchMessage result = webSocketGameService.searchGame(id, 60);

                    if (result != null && result.getMessageType() == MessageType.GAME_FOUND) {
                        System.out.println("✅ Игра найдена! Противник: " + result.getOpponentName());
                        gamePlayMenuCommands.execute(); // Тут по идее лучше сразу передавать id игры
                    } else {
                        System.out.println("❌ Не удалось найти игру. Попробуйте позже.");
                    }
                } catch (InterruptedException e) {
                    log.error("Поиск прерван", e);
                    System.out.println("⚠️ Поиск был прерван");
                    Thread.currentThread().interrupt();
                }
            }
            case 0 -> {
                exitCommand.execute();
                return true;
            }
            default -> {
                System.out.println("Неверный выбор. Попробуйте снова.");
            }
        };

        return false;
    }

    private int getMenuChoice() {
        try {
            return Integer.parseInt(scanner.nextLine());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
