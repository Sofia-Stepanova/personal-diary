package com.example.PersonalDiaryApplication.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.format.DateTimeParseException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void onApiException_validationException_returns400AndStandardBody() {
        ResponseEntity<Map<String, Object>> response =
                handler.onApiException(new ValidationException("Некорректное поле"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("status", 400)
                .containsEntry("error", "Некорректное поле");
    }

    @Test
    void onApiException_notFoundException_returns404AndStandardBody() {
        ResponseEntity<Map<String, Object>> response =
                handler.onApiException(new NotFoundException("Привычка не найдена"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).containsEntry("status", 404)
                .containsEntry("error", "Привычка не найдена");
    }

    @Test
    void onDateParse_invalidDate_returns400AndStandardBody() {
        DateTimeParseException exception = new DateTimeParseException("bad date", "31-12-2026", 0);
        ResponseEntity<Map<String, Object>> response = handler.onDateParse(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("status", 400)
                .containsEntry("error", "Некорректный формат даты. Ожидается ГГГГ-ММ-ДД");
    }

    @Test
    void onUnexpected_internalException_returns500WithoutInternalMessage() {
        ResponseEntity<Map<String, Object>> response =
                handler.onUnexpected(new IllegalStateException("internal-secret"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).containsEntry("status", 500)
                .containsEntry("error", "Внутренняя ошибка сервера. Попробуйте позже");
        assertThat(response.getBody().toString()).doesNotContain("internal-secret");
    }
}

