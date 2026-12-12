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
