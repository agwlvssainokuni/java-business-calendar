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

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** パッケージ構成と依存関係の規則。 */
class ArchitectureTest {

    private static final String ROOT = "cherry.bizcal";
    private static final String DEFINITION = "cherry.bizcal.definition..";
    private static final String SPI = "cherry.bizcal.spi..";
    private static final String YAML = "cherry.bizcal.yaml..";
    private static final String INTERNAL = "cherry.bizcal.internal..";
    private static final String ENGINE = "cherry.bizcal.engine..";

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(ROOT);
    }

    @Test
    void パッケージ間に循環依存がない() {
        // cherry.bizcal 自身も1つのスライスとして扱う
        slices().matching("cherry.(**)").should().beFreeOfCycles().check(classes);
    }

    @Test
    void 公開APIのパッケージは他のパッケージに依存しない() {
        noClasses().that().resideInAPackage(ROOT)
                .should().dependOnClassesThat().resideInAnyPackage(DEFINITION, SPI, YAML, INTERNAL, ENGINE)
                .check(classes);
    }

    @Test
    void internalは標準実装からだけ使う() {
        classes().that().resideInAPackage(INTERNAL)
                .should().onlyBeAccessed().byClassesThat().resideInAnyPackage(ENGINE, INTERNAL)
                .check(classes);
    }

    @Test
    void 標準実装はどこからも使わない() {
        noClasses().that().resideOutsideOfPackage(ENGINE)
                .should().dependOnClassesThat().resideInAPackage(ENGINE)
                .check(classes);
    }

    @Test
    void definitionは値の運び手で他の層に依存しない() {
        noClasses().that().resideInAPackage(DEFINITION)
                .should().dependOnClassesThat().resideInAnyPackage(SPI, YAML, INTERNAL, ENGINE)
                .check(classes);
        // 公開 API のうち、definition が使ってよいのは補正方法だけ
        noClasses().that().resideInAPackage(DEFINITION)
                .should().dependOnClassesThat(DescribedPredicate.describe("cherry.bizcal の AdjustMethod 以外のクラス",
                        (JavaClass c) -> c.getPackageName().equals(ROOT) && !c.isEquivalentTo(AdjustMethod.class)))
                .check(classes);
    }

    @Test
    void definitionはrecordかenumだけ() {
        classes().that().resideInAPackage(DEFINITION).and().areTopLevelClasses()
                .and().doNotHaveSimpleName("package-info")
                .should(new ArchCondition<JavaClass>("be a record or an enum") {
                    @Override
                    public void check(JavaClass item, ConditionEvents events) {
                        boolean ok = item.reflect().isRecord() || item.isEnum();
                        events.add(new SimpleConditionEvent(item, ok, item.getName() + " は record でも enum でもありません"));
                    }
                })
                .check(classes);
    }

    @Test
    void spiは実装の詳細に依存しない() {
        noClasses().that().resideInAPackage(SPI)
                .should().dependOnClassesThat().resideInAnyPackage(YAML, INTERNAL, ENGINE)
                .check(classes);
    }

    @Test
    void yamlは標準実装と内部に依存しない() {
        noClasses().that().resideInAPackage(YAML)
                .should().dependOnClassesThat().resideInAnyPackage(INTERNAL, ENGINE)
                .check(classes);
    }

    @Test
    void YAMLの解析はyamlパッケージだけが行う() {
        noClasses().that().resideOutsideOfPackage(YAML)
                .should().dependOnClassesThat().resideInAPackage("org.snakeyaml..")
                .check(classes);
        noClasses().that().resideOutsideOfPackage(YAML)
                .should().dependOnClassesThat().resideInAPackage(YAML)
                .check(classes);
    }

    @Test
    void 実行時例外はBizcalExceptionを継承し公開APIのパッケージに置く() {
        classes().that().areAssignableTo(RuntimeException.class)
                .and().areTopLevelClasses()
                .should().beAssignableTo(BizcalException.class)
                .andShould().resideInAPackage(ROOT)
                .check(classes);
    }

    @Test
    void すべてのパッケージがNullMarked() {
        classes().should(new ArchCondition<JavaClass>("reside in a @NullMarked package") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                boolean ok = item.getPackage().isAnnotatedWith(NullMarked.class);
                events.add(new SimpleConditionEvent(item, ok,
                        item.getPackageName() + " に @NullMarked がありません（" + item.getName() + "）"));
            }
        }).check(classes);
    }

    @Test
    void ログはSLF4Jだけを使う() {
        noClasses().should().dependOnClassesThat().haveFullyQualifiedName("java.lang.System$Logger")
                .orShould().dependOnClassesThat().resideInAPackage("java.util.logging..")
                .check(classes);
    }
}
