package com.example.PersonalDiaryApplication.service;

import com.example.PersonalDiaryApplication.model.Habit;
import com.example.PersonalDiaryApplication.model.UserState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

class StateStoreTest {
    @TempDir Path tempDir;
    private StateStore store;

    @BeforeEach
    void setUp() {
        store = new StateStore(tempDir);
        store.init();
    }

    @Test
    void read_mutatingReturnedSnapshot_doesNotChangeStoredState() {
        store.write(s -> { s.name = "Исходное"; s.interests.add("наука"); return null; });

        store.read(snapshot -> {
            snapshot.name = "Изменено";
            snapshot.interests.add("спорт");
            return null;
        });

        store.read(snapshot -> {
            assertThat(snapshot.name).isEqualTo("Исходное");
            assertThat(snapshot.interests).containsExactly("наука");
            return null;
        });
    }

    @Test
    void write_thenRecreateStore_restoresSameState() {
        store.write(s -> {
            s.name = "Анна";
            s.birthDate = LocalDate.of(1995, 4, 12);
            s.interests.add("технологии");
            return null;
        });

        StateStore recreated = new StateStore(tempDir);
        recreated.init();
        recreated.read(s -> {
            assertThat(s.name).isEqualTo("Анна");
            assertThat(s.birthDate).isEqualTo(LocalDate.of(1995, 4, 12));
            assertThat(s.interests).containsExactly("технологии");
            return null;
        });
    }

    @Test
    void init_corruptedStateFile_movesItToBackupAndStartsEmpty() throws Exception {
        String broken = "{ broken json";
        Files.writeString(tempDir.resolve("state.json"), broken);

        StateStore fresh = new StateStore(tempDir);
        assertThatCode(fresh::init).doesNotThrowAnyException();

        try (var backups = Files.list(tempDir)) {
            Path backup = backups.filter(p -> p.getFileName().toString().startsWith("state.json.corrupt-"))
                    .findFirst().orElseThrow();
            assertThat(Files.readString(backup)).isEqualTo(broken);
        }
        fresh.read(s -> {
            assertThat(s.name).isEmpty();
            assertThat(s.habits).isEmpty();
            return null;
        });
    }

    @Test
    void init_missingStateFile_startsWithEmptyState() {
        assertThat(tempDir.resolve("state.json")).doesNotExist();

        StateStore fresh = new StateStore(tempDir);
        assertThatCode(fresh::init).doesNotThrowAnyException();
        fresh.read(s -> {
            assertThat(s).isNotNull();
            assertThat(s.name).isEmpty();
            assertThat(s.habits).isEmpty();
            return null;
        });
    }

    @Test
    void write_twentyThreadsTenWritesEach_persistsAllTwoHundredWrites() throws Exception {
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < threads; t++) {
                int threadId = t;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    for (int i = 0; i < 10; i++) {
                        Habit h = new Habit();
                        h.id = threadId + "-" + i;
                        h.title = "Привычка " + threadId + "-" + i;
                        store.write(s -> { s.habits.add(h); return null; });
                    }
                    return null;
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<?> f : futures) f.get(45, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        store.read(s -> {
            assertThat(s.habits).hasSize(200);
            return null;
        });
        StateStore restarted = new StateStore(tempDir);
        restarted.init();
        restarted.read(s -> {
            assertThat(s.habits).hasSize(200);
            return null;
        });
    }

    @Test
    void readWhileWrite_concurrentSnapshotsNeverObserveHalfUpdatedState() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();

        try {
            futures.add(pool.submit(() -> {
                start.await();
                for (int i = 0; i < 100; i++) {
                    boolean a = i % 2 == 0;
                    store.write(s -> {
                        s.name = a ? "A" : "B";
                        s.birthDate = a ? LocalDate.of(2000, 1, 1) : LocalDate.of(2001, 1, 1);
                        return null;
                    });
                }
                return null;
            }));

            for (int r = 0; r < 7; r++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    for (int i = 0; i < 300; i++) {
                        store.read(s -> {
                            if ("A".equals(s.name))
                                assertThat(s.birthDate).isEqualTo(LocalDate.of(2000, 1, 1));
                            else if ("B".equals(s.name))
                                assertThat(s.birthDate).isEqualTo(LocalDate.of(2001, 1, 1));
                            else {
                                assertThat(s.name).isEmpty();
                                assertThat(s.birthDate).isNull();
                            }
                            return null;
                        });
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : futures) f.get(45, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}
