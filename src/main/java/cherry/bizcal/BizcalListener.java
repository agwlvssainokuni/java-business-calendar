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

/**
 * 定義の読み直しの通知を受け取る。
 *
 * <p>通知は読み直しを行ったスレッドで呼び出される。例外を送出しても読み直しの結果には影響しない。</p>
 */
@FunctionalInterface
public interface BizcalListener {

    /**
     * 読み直しが終わったときに呼び出される（変更がなかった場合を含む）。
     *
     * @param result 結果
     */
    void onReload(ReloadResult result);
}
