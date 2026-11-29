// Copyright (c) 2026 ifielsc
// SPDX-License-Identifier: MIT
package com.ifielsc.idict;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ifielsc.idict.contract.catalog.ObjectDetail;
import com.ifielsc.idict.contract.catalog.ObjectSummary;
import com.ifielsc.idict.contract.export.ExportRequest;
import com.ifielsc.idict.contract.knowledge.NoteDTO;
import com.ifielsc.idict.core.catalog.MetadataCodec;
import com.ifielsc.idict.core.export.ExportDocument;
import com.ifielsc.idict.core.export.ExportRenderer;
import com.ifielsc.idict.spi.DatabaseType;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageXYZDestination;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class PdfExportLayoutTest {
    private static final String[] NAMES = {
        "bond_id",
        "bond_code",
        "market_code",
        "bond_name",
        "bond_full_name",
        "currency",
        "issue_date",
        "maturity_date",
        "coupon_rate",
        "issue_amount",
        "issuer_external_rating_institution",
        "payment_frequency",
        "interest_day_count",
        "business_rule_note",
        "listing_date",
        "delisting_date",
        "is_active",
        "remark",
        "business_updated_at"
    };
    private static final String[] LABELS = {
        "债券编号",
        "债券代码",
        "市场代码",
        "债券简称",
        "债券全称",
        "币种",
        "发行日期",
        "到期日期",
        "票面利率",
        "发行规模",
        "发行人外部评级机构",
        "支付频率",
        "计息基准",
        "业务规则说明",
        "上市日期",
        "摘牌日期",
        "是否有效",
        "备注",
        "业务更新时间"
    };

    private NoteDTO note(String label, String remark, String description) {
        return new NoteDTO(
                null,
                "OVERRIDE",
                label,
                label,
                description,
                "每日 / Daily",
                "2026-11-20 16:30:00",
                "1",
                null,
                label,
                remark,
                "RAW_COMMENT_MUST_NOT_OVERRIDE",
                "MANUAL",
                "",
                "",
                null);
    }

    private ExportDocument.Entry entry(
            int id, String name, String label, int count, boolean oversized) {
        var columns = new ArrayList<ObjectDetail.Column>();
        var notes = new LinkedHashMap<String, NoteDTO>();
        for (int i = 0; i < count; i++) {
            String field = i < NAMES.length ? NAMES[i] : "field_" + (i + 1);
            String fieldLabel = i < LABELS.length ? LABELS[i] : "字段 " + (i + 1);
            String type = i == 0 ? "BIGINT" : i == 8 ? "DECIMAL(18,8)" : "VARCHAR(128)";
            String remark =
                    i == 2
                            ? "XSHG：上海；XSHE：深圳；X_CNBD：银行间"
                            : i == 10 ? "评级机构以最新生效公告为准；未公开评级机构时留空。" : "";
            if (i == 13)
                remark =
                        oversized
                                ? "LONG_REMARK_BEGIN "
                                        + "完整保留中文与标点 USD;CNY;CAD. ".repeat(260)
                                        + " LONG_REMARK_END"
                                : "记录适用的业务口径。发行公告与后续变更不一致时，以最新生效文件为准；不同市场代码分别维护。";
            columns.add(
                    new ObjectDetail.Column(
                            field,
                            i + 1,
                            type,
                            "STRING",
                            128L,
                            null,
                            null,
                            i > 1,
                            null,
                            null,
                            "RAW_COMMENT_MUST_NOT_OVERRIDE",
                            Map.of()));
            notes.put(field, note(fieldLabel, remark, ""));
        }
        var primary =
                new ObjectDetail.Constraint(
                        "pk",
                        "PRIMARY_KEY",
                        null,
                        null,
                        null,
                        null,
                        List.of(new ObjectDetail.ConstraintColumn(1, "bond_id", null)));
        var duplicateIndex =
                new ObjectDetail.Index(
                        "pk_duplicate",
                        true,
                        null,
                        null,
                        Map.of(),
                        List.of(new ObjectDetail.IndexColumn(1, "bond_id", null, null, false)));
        var unique =
                new ObjectDetail.Index(
                        "uk_code",
                        true,
                        null,
                        null,
                        Map.of(),
                        List.of(
                                new ObjectDetail.IndexColumn(1, "bond_code", null, null, false),
                                new ObjectDetail.IndexColumn(2, "market_code", null, null, false)));
        var summary =
                new ObjectSummary(
                        Integer.toString(id),
                        "1",
                        "k" + id,
                        "fixture",
                        "finance",
                        "TABLE",
                        name,
                        null,
                        label,
                        "NOT_APPLICABLE",
                        null);
        var definition =
                new ObjectDetail.Definition(
                        new ObjectDetail.Locator("fixture", "finance", "TABLE", name, null),
                        label,
                        null,
                        "NOT_APPLICABLE",
                        Map.of(),
                        columns,
                        List.of(primary),
                        List.of(duplicateIndex, unique),
                        List.of(),
                        List.of());
        var detail =
                new ObjectDetail(
                        summary,
                        definition,
                        note(label, "", "记录债券基础属性、发行信息与计息规则，供字典检索和字段释义参考。"),
                        notes,
                        List.of(),
                        null,
                        List.of());
        return new ExportDocument.Entry(
                "k" + id, "示例金融库", DatabaseType.MYSQL, List.of(), detail, null, List.of(), null);
    }

    private byte[] render(
            String locale,
            List<ExportDocument.Entry> entries,
            Map<String, List<ExportDocument.Category>> paths,
            String filename)
            throws Exception {
        byte[] output =
                new ExportRenderer((a, b, c, d) -> List.of(), new MetadataCodec(new ObjectMapper()))
                        .render(
                                new ExportDocument(locale, "2026-11-22 20:30:15", entries, paths),
                                new ExportRequest(
                                        List.of("1"), null, "PDF", locale, false, null, null, null))
                        .bytes();
        Path directory = Path.of(System.getProperty("idict.reportRoot"), "pdf-preview");
        Files.createDirectories(directory);
        Files.write(directory.resolve(filename + ".pdf"), output);
        return output;
    }

    private String page(PDDocument document, int number) throws IOException {
        var stripper = new PDFTextStripper();
        stripper.setStartPage(number);
        stripper.setEndPage(number);
        return stripper.getText(document);
    }

    @ParameterizedTest
    @ValueSource(strings = {"zh-CN", "en"})
    void hierarchicalContentsAndBodyUseOneSequenceAndExactDestinations(String locale)
            throws Exception {
        var entries =
                List.of(
                        entry(1, "tbnd", "债券基本信息", 38, false),
                        entry(2, "tbnd_series", "债券行情", 6, false),
                        entry(3, "tcb_bond", "中债估值", 4, false),
                        entry(4, "tcompany", "主体信息", 3, false),
                        entry(5, "tir_benchmark", "利率基准", 3, false),
                        entry(6, "dictionary_change_event", "字典变更事件记录", 3, false));
        var bond = new ExportDocument.Category(1, "债券", 10);
        var paths =
                Map.of(
                        "k1", List.of(bond, new ExportDocument.Category(11, "债券基本信息", 10)),
                        "k2", List.of(bond, new ExportDocument.Category(12, "债券行情", 20)),
                        "k3",
                                List.of(
                                        bond,
                                        new ExportDocument.Category(13, "债券估值", 30),
                                        new ExportDocument.Category(131, "中债估值", 10)),
                        "k4", List.of(new ExportDocument.Category(2, "主体", 20)),
                        "k5",
                                List.of(
                                        new ExportDocument.Category(3, "利率", 30),
                                        new ExportDocument.Category(31, "利率基准", 10)));
        try (var doc = Loader.loadPDF(render(locale, entries, paths, "multi-" + locale))) {
            assertThat(page(doc, 1))
                    .contains("示例金融库", "2026-11-22")
                    .doesNotContain("20:30:15", "1.0.0", "Object count", "对象数量");
            String contents = page(doc, 2);
            assertThat(contents)
                    .contains(
                            "1.1.1  tbnd",
                            "1.2.1  tbnd_series",
                            "1.3.1.1  tcb_bond",
                            "2.1  tcompany",
                            "3.1.1  tir_benchmark",
                            "4.1  dictionary_change_event");
            assertThat(contents.indexOf("tbnd_series")).isLessThan(contents.indexOf("tcb_bond"));
            var outline = doc.getDocumentCatalog().getDocumentOutline().getFirstChild();
            assertThat(outline.getTitle()).isEqualTo("1 债券");
            assertThat(outline.getFirstChild().getFirstChild().getTitle()).startsWith("1.1.1 tbnd");
            for (var annotation : doc.getPage(1).getAnnotations()) {
                var link = (PDAnnotationLink) annotation;
                var dest =
                        (PDPageXYZDestination) ((PDActionGoTo) link.getAction()).getDestination();
                assertThat(dest.getTop()).isGreaterThan(100);
                assertThat(doc.getPages().indexOf(dest.getPage())).isGreaterThanOrEqualTo(2);
            }
            String text = new PDFTextStripper().getText(doc);
            assertThat(text)
                    .contains("bond_code,market_code")
                    .doesNotContain(
                            "RAW_COMMENT_MUST_NOT_OVERRIDE",
                            "Sample data is not included.",
                            "未包含样例数据",
                            "Schema",
                            "pk_duplicate");
            assertNoHorizontalOverflow(doc);
        }
    }

    @Test
    void singleTableHasNoContentsAndShortTablesShareBodyPage() throws Exception {
        try (var doc =
                Loader.loadPDF(
                        render(
                                "zh-CN",
                                List.of(entry(1, "tbnd", "债券基本信息", 3, false)),
                                Map.of(),
                                "single-zh-CN"))) {
            assertThat(doc.getNumberOfPages()).isEqualTo(2);
            assertThat(page(doc, 2)).contains("1  tbnd").doesNotContain("返回目录", "目录\n");
            assertThat(doc.getPage(1).getAnnotations()).isEmpty();
        }
        try (var doc =
                Loader.loadPDF(
                        render(
                                "zh-CN",
                                List.of(
                                        entry(1, "table_10", "十", 1, false),
                                        entry(2, "table_2", "二", 1, false)),
                                Map.of(),
                                "short-tables"))) {
            assertThat(doc.getNumberOfPages()).isEqualTo(3);
            assertThat(page(doc, 3)).contains("1  table_2", "2  table_10");
            var links = doc.getPage(1).getAnnotations();
            int first =
                    ((PDPageXYZDestination)
                                    ((PDActionGoTo) ((PDAnnotationLink) links.get(0)).getAction())
                                            .getDestination())
                            .getTop();
            int second =
                    ((PDPageXYZDestination)
                                    ((PDActionGoTo) ((PDAnnotationLink) links.get(1)).getAction())
                                            .getDestination())
                            .getTop();
            assertThat(first).isGreaterThan(second);
        }
    }

    @Test
    void oversizedRemarkRetainsFullTextAndRepeatsFieldIdentity() throws Exception {
        try (var doc =
                Loader.loadPDF(
                        render(
                                "zh-CN",
                                List.of(entry(1, "tbnd", "债券基本信息", 19, true)),
                                Map.of(),
                                "oversized-row"))) {
            String all = new PDFTextStripper().getText(doc);
            assertThat(all.replaceAll("\\s+", "")).contains("LONG_REMARK_BEGIN", "LONG_REMARK_END");
            assertThat(all.replaceAll("\\s+", "").split("完整保留中文与标点", -1).length - 1).isEqualTo(260);
            for (int i = 3; i <= doc.getNumberOfPages(); i++) {
                String text = page(doc, i);
                if (text.contains("完整保留"))
                    assertThat(text.replaceAll("\\s+", "")).contains("business_rule_note", "字段名");
            }
            assertNoHorizontalOverflow(doc);
        }
    }

    @Test
    void multipleContentsPagesKeepLongIdentifiersAndActualPageNumbers() throws Exception {
        var entries = new ArrayList<ExportDocument.Entry>();
        for (int i = 1; i <= 60; i++)
            entries.add(
                    entry(
                            i,
                            "long_dictionary_table_identifier_" + i + "_with_complete_underscores",
                            "多页目录中的完整中文名称",
                            1,
                            false));
        try (var doc = Loader.loadPDF(render("en", entries, Map.of(), "multipage-contents"))) {
            assertThat(page(doc, 3)).contains("Contents");
            int links = 0;
            for (int i = 1; i < doc.getNumberOfPages(); i++)
                for (var annotation : doc.getPage(i).getAnnotations()) {
                    var target =
                            (PDPageXYZDestination)
                                    ((PDActionGoTo) ((PDAnnotationLink) annotation).getAction())
                                            .getDestination();
                    if (doc.getPages().indexOf(target.getPage()) <= i) continue;
                    links++;
                    assertThat(page(doc, doc.getPages().indexOf(target.getPage()) + 1))
                            .contains("long_dictionary_table_identifier_");
                }
            assertThat(links).isEqualTo(60);
            assertNoHorizontalOverflow(doc);
        }
    }

    private void assertNoHorizontalOverflow(PDDocument doc) throws IOException {
        new PDFTextStripper() {
            @Override
            protected void processTextPosition(TextPosition position) {
                assertThat(position.getXDirAdj()).isGreaterThanOrEqualTo(45f);
                assertThat(position.getXDirAdj() + position.getWidthDirAdj())
                        .isLessThanOrEqualTo(550f);
                super.processTextPosition(position);
            }
        }.getText(doc);
    }
}
