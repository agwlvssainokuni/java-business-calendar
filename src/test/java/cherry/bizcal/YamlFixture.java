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

package cherry.bizcal;

import cherry.bizcal.yaml.YamlCalendarSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 試験用に YAML の定義ファイルを書き出す。 */
final class YamlFixture {

    final Path basedir;

    YamlFixture(Path basedir) {
        this.basedir = basedir;
        try {
            Files.createDirectories(basedir.resolve("calendars"));
            Files.createDirectories(basedir.resolve("holiday-sets"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    YamlFixture calendar(String id, YamlText yaml) {
        return calendar(id, yaml.text());
    }

    YamlFixture holidaySet(String id, YamlText yaml) {
        return holidaySet(id, yaml.text());
    }

    YamlFixture calendar(String id, String yaml) {
        return write("calendars/" + id + ".yml", yaml);
    }

    YamlFixture holidaySet(String id, String yaml) {
        return write("holiday-sets/" + id + ".yml", yaml);
    }

    YamlFixture write(String path, String content) {
        try {
            Files.writeString(basedir.resolve(path), content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return this;
    }

    YamlCalendarSource source() {
        return new YamlCalendarSource(basedir);
    }

    /** 2024〜2025 年の日本の祝日（一部）。有効範囲は 2020〜2030 年。 */
    static final String JP_NATIONAL = """
            id: jp-national
            coverage: {from: 2020-01-01, to: 2030-12-31}
            dates:
              - {date: 2024-01-01, name: 元日}
              - {date: 2024-01-08, name: 成人の日}
              - {date: 2024-02-12, name: 建国記念の日 振替休日}
              - {date: 2024-04-29, name: 昭和の日}
              - {date: 2024-05-03, name: 憲法記念日}
              - {date: 2024-05-06, name: こどもの日 振替休日}
              - {date: 2024-12-31, name: 大晦日（試験用）}
              - {date: 2025-01-01, name: 元日}
              - {date: 2025-01-13, name: 成人の日}
            """;

    /** 平日営業、jp-national 参照、締め日を差し替えられるカレンダー。 */
    static YamlText calendar(String id, String months, String years) {
        return YamlText.of("""
                id: %s
                timezone: Asia/Tokyo
                coverage: {from: 2022-01-01, to: 2027-12-31}
                businessDate:
                  source: clock
                workdays:
                  weekdays: [MON, TUE, WED, THU, FRI]
                  holidaySets: [jp-national]
                months:
                %s
                years:
                %s
                """.formatted(id, months.indent(2).stripTrailing(), years.indent(2).stripTrailing()));
    }
}
