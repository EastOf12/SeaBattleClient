package ru.service.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import ru.service.MessageType;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SearchMessage {
    private MessageType messageType;
    private Long gameId;
    private String opponentName;
    private String errorMessage;
}

