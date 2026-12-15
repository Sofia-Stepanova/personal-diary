package com.example.PersonalDiaryApplication.service;
import com.example.PersonalDiaryApplication.model.UserState;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

@Service
public class StateStore {

    private static final Logger log = LoggerFactory.getLogger(StateStore.class);


    private final Path dir;
    private final Path file;

    public StateStore() {
        this(Path.of("data"));
    }

    // Для тестов: изолированная папка (@TempDir)
    public StateStore(Path dir) {
        this.dir = dir;
        this.file = dir.resolve("state.json");
    }

    private final ObjectMapper mapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    private UserState state = new UserState();
    private final ReentrantLock lock = new ReentrantLock(); //защита от гонок

    @PostConstruct
    void init() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            state = mapper.readValue(file.toFile(), UserState.class);
        } catch (Exception e) {
            String stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
                    .format(LocalDateTime.now());
            Path backup = dir.resolve("state.json.corrupt-" + stamp + ".json");
            try {
                Files.createDirectories(dir);
                Files.move(file, backup);
                log.error("state.json повреждён, перемещён в {}. Начинаю с пустого состояния", backup, e);
            } catch (IOException io) {
                log.error("state.json повреждён и не перемещается ({}). Удалите файл вручную перед следующей записью",
                        io.getMessage(), e);
            }
            state = new UserState();
        }
    }

    public <T> T read(Function<UserState, T> fn) {
        lock.lock();
        try {
            return fn.apply(deepCopy(state));
        } finally {
            lock.unlock();
        }
    }

    public <T> T write(Function<UserState, T> fn) {
        lock.lock();
        try {
            // Работаем с копией, а не с живым состоянием
            UserState candidate = deepCopy(state);
            //Если функция упадет — состояние не тронуто вообще
            T result = fn.apply(candidate);
            //Если запись упадет — в памяти старое состояние
            save(candidate);
            // Фиксируем только после успешной записи на диск
            state = candidate;
            return result;
        } finally {
            lock.unlock();
        }
    }

    private UserState deepCopy(UserState source) {
        try {
            return mapper.readValue(mapper.writeValueAsString(source), UserState.class);
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось скопировать состояние", e);
        }
    }

    private void save(UserState snapshot) {
        try {
            Files.createDirectories(dir);
            Path tmp = dir.resolve("state.json.tmp");
            mapper.writeValue(tmp.toFile(), snapshot);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE); //атомарное переименование
            } catch (AtomicMoveNotSupportedException e) {
                // запасной путь для файловых систем без атомарного move
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Не удалось сохранить состояние", e);
        }
    }
}