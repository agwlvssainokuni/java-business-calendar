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

import cherry.bizcal.BizcalListener;
import cherry.bizcal.CalendarDefinitionException;
import cherry.bizcal.CalendarNotFoundException;
import cherry.bizcal.DefinitionError;
import cherry.bizcal.ReloadResult;
import cherry.bizcal.definition.CalendarDefinitions;
import cherry.bizcal.internal.CalendarCompiler;
import cherry.bizcal.internal.CompiledCalendar;
import cherry.bizcal.spi.CalendarSource;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 計算済みの不変スナップショットを保持し、定義の読み直しで丸ごと差し替える。
 *
 * <p>差し替えは参照の不可分な書き換えなので、読み直し中も問い合わせは止まらない。
 * 検証に失敗した場合は直前のスナップショットを使い続け、ログとリスナーで知らせる。</p>
 */
final class SnapshotHolder implements AutoCloseable {

    /** ロガー名は利用者向けに公開している DefaultBizcal のものを使う（README に記載）。 */
    @SuppressWarnings("LoggerInitializedWithForeignClass")
    private static final Logger LOG = LoggerFactory.getLogger(DefaultBizcal.class);

    /** 不変のスナップショット。 */
    private record Snapshot(Map<String, CompiledCalendar> calendars, CalendarDefinitions definitions,
            @Nullable String fingerprint) {
    }

    private final CalendarSource source;
    private final String defaultCalendar;
    private final boolean storeAvailable;
    private final List<BizcalListener> listeners;
    private final @Nullable ScheduledExecutorService scheduler;

    private volatile Snapshot snapshot;

    /**
     * 定義を読み込み、検証して作る。
     *
     * @throws CalendarDefinitionException 定義エラーがある場合
     */
    SnapshotHolder(CalendarSource source, String defaultCalendar, boolean storeAvailable,
            List<BizcalListener> listeners, @Nullable Duration reloadInterval) {
        this.source = source;
        this.defaultCalendar = defaultCalendar;
        this.storeAvailable = storeAvailable;
        this.listeners = List.copyOf(listeners);

        String fingerprint = source.fingerprint().orElse(null);
        this.snapshot = createSnapshot(source.load(), fingerprint);

        if (reloadInterval != null) {
            this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "bizcal-reload");
                t.setDaemon(true);
                return t;
            });
            long millis = reloadInterval.toMillis();
            var _ = scheduler.scheduleWithFixedDelay(this::reloadQuietly, millis, millis, TimeUnit.MILLISECONDS);
        } else {
            this.scheduler = null;
        }
    }

    /** 現在のスナップショットから、カレンダーを取得する。 */
    CompiledCalendar calendar(String name) {
        CompiledCalendar c = snapshot.calendars().get(name);
        if (c == null) {
            throw new CalendarNotFoundException(name);
        }
        return c;
    }

    private Snapshot createSnapshot(CalendarDefinitions definitions, @Nullable String fingerprint) {
        Map<String, CompiledCalendar> calendars = CalendarCompiler.compile(definitions, storeAvailable);
        if (!calendars.containsKey(defaultCalendar)) {
            throw new CalendarDefinitionException(List.of(new DefinitionError("(設定)", "defaultCalendar",
                    "標準カレンダーが定義されていません: " + defaultCalendar)));
        }
        return new Snapshot(calendars, definitions, fingerprint);
    }

    /** 定義を読み直す。変更がなければ読み直さない。 */
    synchronized ReloadResult reload() {
        ReloadResult result;
        try {
            Snapshot current = snapshot;
            String fingerprint = source.fingerprint().orElse(null);
            if (fingerprint != null && fingerprint.equals(current.fingerprint())) {
                result = ReloadResult.unchanged();
            } else {
                CalendarDefinitions definitions = source.load();
                if (definitions.equals(current.definitions())) {
                    snapshot = new Snapshot(current.calendars(), current.definitions(), fingerprint);
                    result = ReloadResult.unchanged();
                } else {
                    snapshot = createSnapshot(definitions, fingerprint);
                    result = ReloadResult.applied();
                    LOG.info("業務カレンダーの定義を読み直しました");
                }
            }
        } catch (RuntimeException e) {
            result = ReloadResult.failed(e);
            LOG.error("業務カレンダーの定義の読み直しに失敗したため、直前の定義を使い続けます", e);
        }
        for (BizcalListener listener : listeners) {
            try {
                listener.onReload(result);
            } catch (RuntimeException e) {
                LOG.warn("読み直しの通知に失敗しました", e);
            }
        }
        return result;
    }

    private void reloadQuietly() {
        try {
            reload();
        } catch (Throwable t) {
            LOG.error("業務カレンダーの定義の変更確認に失敗しました", t);
        }
    }

    /** 一定間隔の変更確認を止める。 */
    @Override
    public void close() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }
}
