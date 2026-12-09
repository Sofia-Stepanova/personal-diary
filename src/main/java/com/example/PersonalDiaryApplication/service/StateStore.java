package com.example.PersonalDiaryApplication.service;

import com.example.PersonalDiaryApplication.model.UserState;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

@Service
public class StateStore {

    private static final Path DIR = Path.of("data");
    private static final Path FILE = DIR.resolve("state.json");

    private final ObjectMapper mapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private UserState state = new UserState();
    private final ReentrantLock lock = new ReentrantLock();//защита от гонок

    @PostConstruct
    void init() {
        try {
            if (Files.exists(FILE)) {
                state = mapper.readValue(FILE.toFile(), UserState.class);
            }
        } catch (Exception e) {

            state = new UserState();
            System.err.println("Не удалось прочитать " + FILE + ", начинаю с пустого состояния: " + e.getMessage());
        }
    }


    public <T> T read(Function<UserState, T> fn) {
        lock.lock();
        try {
            return fn.apply(state);
        } finally {
            lock.unlock();
        }
    }


    public <T> T write(Function<UserState, T> fn) {
        lock.lock();
        try {
            T result = fn.apply(state);
            save();
            return result;
        } finally {
            lock.unlock();
        }
    }

    private void save() {
        try {
            Files.createDirectories(DIR);
            Path tmp = DIR.resolve("state.json.tmp");
            mapper.writeValue(tmp.toFile(), state);
            Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); //атомарное переименование
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось сохранить состояние", e);
        }
    }
}
