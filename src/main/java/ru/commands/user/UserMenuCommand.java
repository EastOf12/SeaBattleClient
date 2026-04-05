package ru.commands.user;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import ru.commands.Command;

import java.util.Scanner;

@Component
@AllArgsConstructor
public class UserMenuCommand implements Command {
    private final Scanner scanner;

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
        System.out.println("\n=== Меню пользователей ===");
        System.out.println("1. Создать пользователя");
        System.out.println("2. Просмотреть пользователя");
        System.out.println("3. Обновить пользователя");
        System.out.println("4. Удалить пользователя");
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
            case 1 -> {
                System.out.println("Выполнить");
                break;
            }
            case 2 -> {
                System.out.println("Выполнить");
                break;
            }
            case 3 -> {
                System.out.println("Выполнить");
                break;
            }
            case 4 -> {
                System.out.println("Выполнить");
                break;
            }
            case 0 -> {
                return true;
            }
            default -> {
                System.out.println("Неверный выбор. Попробуйте снова.");
            }
        };

        return false;
    }
}
