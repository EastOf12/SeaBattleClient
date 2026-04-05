package ru;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import ru.commands.MainMenuCommand;

import java.util.Scanner;

@Slf4j
@SpringBootApplication
public class SeaBattleClient {
    private final MainMenuCommand mainMenuCommand;
    private final Scanner scanner;
    private final ApplicationContext context;

    public SeaBattleClient(MainMenuCommand mainMenuCommand, Scanner scanner, ApplicationContext context) {
        this.mainMenuCommand = mainMenuCommand;
        this.scanner = scanner;
        this.context = context;
    }

    public static void main(String[] args) {
        ApplicationContext context = SpringApplication.run(SeaBattleClient.class, args);
        SeaBattleClient app = context.getBean(SeaBattleClient.class);
        log.info("Sea battle started");

        app.run();
    }

    public void run() {
        try {
            // Запускаем главное меню.
            mainMenuCommand.execute();
        } finally {
            log.info("Завершение работы приложения...");
            scanner.close();

            if (context instanceof ConfigurableApplicationContext configurableContext) {
                configurableContext.close();
            }
        }
    }
}