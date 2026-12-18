/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cherry.bizcal.yaml;

import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.DefinitionError;
import cherry.bizcal.definition.CalendarDefinition;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.definition.HolidaySetDefinition;
import cherry.bizcal.spi.CalendarSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * ディレクトリ上の YAML ファイルからカレンダー定義を読み込む {@link CalendarSource}。
 *
 * <pre>
 * {basedir}/
 *   calendars/     … カレンダー定義（{id}.yml）
 *   holiday-sets/  … 休日セット（{id}.yml）
 * </pre>
 *
 * <p>カレンダー1つにつきファイル1つ、休日セット1つにつきファイル1つで定義する。ファイル名（拡張子を除く）は
 * {@code id} と一致させる。複数ファイルの暗黙の合成はしない。</p>
 */
public final class YamlCalendarSource implements CalendarSource {

    private static final String CALENDARS = "calendars";
    private static final String HOLIDAY_SETS = "holiday-sets";
    private static final String EXTENSION = ".yml";

    private final Path basedir;

    /**
     * @param basedir 定義を置くディレクトリ
     */
    public YamlCalendarSource(Path basedir) {
        this.basedir = Objects.requireNonNull(basedir, "basedir");
    }

    @Override
    public CalendarDefinitions load() {
        List<DefinitionError> errors = new ArrayList<>();
        List<CalendarDefinition> calendars = new ArrayList<>();
        List<HolidaySetDefinition> holidaySets = new ArrayList<>();

        for (Path file : files(CALENDARS, true, errors)) {
            String origin = origin(CALENDARS, file);
            CalendarDefinition def = YamlDefinitionParser.parseCalendar(origin, id(file), read(file), errors);
            if (def != null) {
                calendars.add(def);
            }
        }
        for (Path file : files(HOLIDAY_SETS, false, errors)) {
            String origin = origin(HOLIDAY_SETS, file);
            HolidaySetDefinition def = YamlDefinitionParser.parseHolidaySet(origin, id(file), read(file), errors);
            if (def != null) {
                holidaySets.add(def);
            }
        }

        if (!errors.isEmpty()) {
            throw new CalendarDefinitionException(errors);
        }
        return new CalendarDefinitions(calendars, holidaySets);
    }

    /** すべての定義ファイルの名前と内容から求めた SHA-256。 */
    @Override
    public Optional<String> fingerprint() {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        List<DefinitionError> ignored = new ArrayList<>();
        for (String dir : List.of(CALENDARS, HOLIDAY_SETS)) {
            for (Path file : files(dir, false, ignored)) {
                digest.update(origin(dir, file).getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                try {
                    digest.update(Files.readAllBytes(file));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                digest.update((byte) 0);
            }
        }
        return Optional.of(HexFormat.of().formatHex(digest.digest()));
    }

    private List<Path> files(String dir, boolean required, List<DefinitionError> errors) {
        Path path = basedir.resolve(dir);
        if (!Files.isDirectory(path)) {
            if (required) {
                errors.add(new DefinitionError(dir + "/", "", "ディレクトリがありません: " + path));
            }
            return List.of();
        }
        try (Stream<Path> s = Files.list(path)) {
            List<Path> files = new ArrayList<>();
            for (Path file : s.sorted().toList()) {
                String name = file.getFileName().toString();
                if (!Files.isRegularFile(file) || name.startsWith(".")) {
                    continue;
                }
                if (name.endsWith(EXTENSION)) {
                    files.add(file);
                } else if (name.endsWith(".yaml")) {
                    errors.add(new DefinitionError(dir + "/" + name, "", "拡張子は .yml にしてください"));
                }
            }
            return List.copyOf(files);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String origin(String dir, Path file) {
        return dir + "/" + file.getFileName();
    }

    private static String id(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.length() - EXTENSION.length());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
