/**
 * カレンダー定義のモデル。{@link cherry.bizcal.spi.CalendarSource} はこのモデルで定義を返す。
 *
 * <p>このパッケージのレコードは値を運ぶだけで、意味の検証（値の範囲、参照、単調性など）は
 * 読み込み時にまとめて行う。そのため、YAML 以外の供給元でも同じ検証が適用される。</p>
 */
@NullMarked
package cherry.bizcal.definition;

import org.jspecify.annotations.NullMarked;
