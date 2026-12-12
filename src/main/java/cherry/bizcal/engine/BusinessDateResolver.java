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
package cherry.bizcal.engine;

import cherry.bizcal.BusinessDateUnavailableException;
import cherry.bizcal.definition.BusinessDateSource;
import cherry.bizcal.internal.CompiledCalendar;
import cherry.bizcal.spi.BusinessDateStore;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.zone.ZoneOffsetTransition;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 業務日付・業務日時を決める。カレンダーに宣言したタイムゾーンで計算し、JVM の既定タイムゾーンには依存しない。
 *
 * <p>業務日付と業務日時は、それぞれ時計を1回だけ読んで求める。</p>
 */
final class BusinessDateResolver {

    private final Clock clock;
    private final @Nullable BusinessDateStore store;

    BusinessDateResolver(Clock clock, @Nullable BusinessDateStore store) {
        this.clock = clock;
        this.store = store;
    }

    /** {@code managed} 方式の業務日付の保存先が設定されているなら {@code true}。 */
    boolean storeAvailable() {
        return store != null;
    }

    /** 業務日付。 */
    LocalDate today(CompiledCalendar c) {
        if (c.businessDateSource() == BusinessDateSource.MANAGED) {
            return managedDate(c);
        }
        return clockDate(clock.instant(), c.timezone(), c.dayStart());
    }

    /** 業務日時。{@code managed} 方式は業務日付と現在時刻の時刻部分を組み合わせる。 */
    LocalDateTime now(CompiledCalendar c) {
        LocalDateTime local = LocalDateTime.ofInstant(clock.instant(), c.timezone());
        if (c.businessDateSource() == BusinessDateSource.MANAGED) {
            return LocalDateTime.of(managedDate(c), local.toLocalTime());
        }
        return local;
    }

    /**
     * {@code clock} 方式の業務日付。現在時刻から日替わり時刻を引いた日時の日付を基本とする。
     *
     * <p>夏時間の境目では、壁時計の時刻の計算だけだと業務日付が戻ることがある（日替わり時刻が1日に2回来る日）。
     * そこで、業務日付が時間とともに戻らないよう、実際に日替わりする瞬間と比べて補正する。</p>
     * <ul>
     * <li>日替わり時刻が2回ある日は、1回目で日替わりする。</li>
     * <li>日替わり時刻が存在しない日は、時計がその時刻を飛び越えた瞬間（夏時間の開始）に日替わりする。</li>
     * </ul>
     */
    private static LocalDate clockDate(Instant instant, ZoneId zone, LocalTime dayStart) {
        LocalDate date = LocalDateTime.ofInstant(instant, zone).minusNanos(dayStart.toNanoOfDay()).toLocalDate();
        if (!instant.isBefore(dayStartInstant(date.plusDays(1), zone, dayStart))) {
            return date.plusDays(1);
        }
        if (instant.isBefore(dayStartInstant(date, zone, dayStart))) {
            return date.minusDays(1);
        }
        return date;
    }

    /** 業務日付 date が始まる瞬間。 */
    private static Instant dayStartInstant(LocalDate date, ZoneId zone, LocalTime dayStart) {
        LocalDateTime local = date.atTime(dayStart);
        ZoneOffsetTransition transition = zone.getRules().getTransition(local);
        if (transition != null && transition.isGap()) {
            return transition.getInstant();
        }
        // 2回ある時刻は早い方（夏時間のオフセット）
        return ZonedDateTime.ofLocal(local, zone, null).toInstant();
    }

    private LocalDate managedDate(CompiledCalendar c) {
        BusinessDateStore s = store;
        if (s == null) {
            throw new BusinessDateUnavailableException(c.id(), "BusinessDateStore が設定されていません", null);
        }
        Optional<LocalDate> date;
        try {
            date = s.getBusinessDate(c.id());
        } catch (RuntimeException e) {
            throw new BusinessDateUnavailableException(c.id(), "保存先からの取得に失敗しました", e);
        }
        if (date == null || date.isEmpty()) {
            throw new BusinessDateUnavailableException(c.id(), "保存先に業務日付がありません", null);
        }
        return date.get();
    }
}
